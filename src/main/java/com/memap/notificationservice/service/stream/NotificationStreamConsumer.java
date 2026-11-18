package com.memap.notificationservice.service.stream;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.memap.notificationservice.config.NotificationStreamProperties;
import com.memap.notificationservice.dto.NotificationPushEvent;
import com.memap.notificationservice.exception.AppException;
import com.memap.notificationservice.exception.ErrorCode;
import com.memap.notificationservice.model.Channel;
import com.memap.notificationservice.model.Notification;
import com.memap.notificationservice.model.NotificationEventType;
import com.memap.notificationservice.repository.NotificationMongoRepository;
import com.memap.notificationservice.repository.NotificationTemplateMongoRepository;
import com.memap.notificationservice.repository.document.NotificationTemplateDocument;
import com.memap.notificationservice.repository.mapper.NotificationPersistenceMapper;
import com.memap.notificationservice.service.CommunityNotificationContent;
import com.memap.notificationservice.service.NotificationContent;
import com.memap.notificationservice.service.NotificationPubSubPublisher;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationStreamConsumer {

  private final StringRedisTemplate stringRedisTemplate;
  private final NotificationStreamProperties streamProperties;
  private final NotificationMongoRepository notificationMongoRepository;
  private final NotificationTemplateMongoRepository notificationTemplateMongoRepository;
  private final NotificationPubSubPublisher notificationPubSubPublisher;
  private final ObjectMapper objectMapper;

  private volatile boolean running = true;
  private volatile Thread consumerThread;

  @PostConstruct
  void start() {
    consumerThread = Thread.ofVirtual().name("stream-consumer").start(this::pollLoop);
  }

  @PreDestroy
  void stop() {
    running = false;
    if (consumerThread != null) {
      consumerThread.interrupt();
    }
  }

  @SuppressWarnings("unchecked")
  void pollLoop() {
    while (running) {
      try {
        List<MapRecord<String, Object, Object>> records = stringRedisTemplate.opsForStream().read(
            Consumer.from(streamProperties.getGroupName(), streamProperties.getConsumerName()),
            StreamReadOptions.empty().count(10).block(Duration.ofSeconds(2)),
            StreamOffset.create(streamProperties.getStreamName(), ReadOffset.lastConsumed()));

        if (records == null || records.isEmpty()) {
          continue;
        }

        for (MapRecord<String, Object, Object> record : records) {
          processMessage(record);
        }
      } catch (Exception ex) {
        if (isNoGroupError(ex)) {
          log.warn("Consumer group not found, attempting to recreate before retry...");
          ensureGroupExists();
        } else {
          log.error("Stream polling failed: {}", ex.getMessage(), ex);
        }
        try {
          Thread.sleep(1000);
        } catch (InterruptedException interruptedException) {
          Thread.currentThread().interrupt();
          return;
        }
      }
    }
  }

  private boolean isNoGroupError(Exception ex) {
    Throwable cause = ex;
    while (cause != null) {
      if (cause.getMessage() != null && cause.getMessage().contains("NOGROUP")) {
        return true;
      }
      cause = cause.getCause();
    }
    return false;
  }

  private void ensureGroupExists() {
    String streamName = streamProperties.getStreamName();
    String groupName = streamProperties.getGroupName();
    try {
      stringRedisTemplate.execute((RedisConnection connection) -> {
        connection.execute("XGROUP",
            "CREATE".getBytes(StandardCharsets.UTF_8),
            streamName.getBytes(StandardCharsets.UTF_8),
            groupName.getBytes(StandardCharsets.UTF_8),
            "$".getBytes(StandardCharsets.UTF_8),
            "MKSTREAM".getBytes(StandardCharsets.UTF_8));
        return null;
      });
      log.info("Consumer group '{}' ensured on stream '{}'", groupName, streamName);
    } catch (RuntimeException ex) {
      if (ex.getMessage() != null && ex.getMessage().contains("BUSYGROUP")) {
        log.debug("Consumer group '{}' already exists", groupName);
      } else {
        log.warn("Failed to ensure consumer group: {}", ex.getMessage());
      }
    }
  }

  public void processMessage(MapRecord<String, Object, Object> record) {
    String messageId = record.getId().getValue();
    Map<Object, Object> rawValues = record.getValue();

    String templateKey = getValue(rawValues, "template_key");
    String originService = getValue(rawValues, "origin_service");
    String receiverUserId = getValue(rawValues, "receiver_user_id");
    String referenceType = getValue(rawValues, "reference_type");
    String referenceId = getValue(rawValues, "reference_id");
    String metadataJson = getValue(rawValues, "metadata");

    try {
      NotificationEventType.from(templateKey);
    } catch (AppException ex) {
      if (ex.getErrorCode() == ErrorCode.INVALID_EVENT_TYPE) {
        log.warn("Invalid template_key '{}' for message {}", templateKey, messageId);
        acknowledge(messageId);
        return;
      }
      throw ex;
    }

    if (!StringUtils.hasText(receiverUserId)) {
      log.warn("Missing receiver_user_id for message {}", messageId);
      acknowledge(messageId);
      return;
    }

    Map<String, String> metadata = parseMetadata(metadataJson);
    String deduplicationId = deduplicationId(templateKey, metadata, messageId);
    if (notificationMongoRepository.existsByStreamMessageId(deduplicationId)) {
      acknowledge(messageId);
      return;
    }

    NotificationTemplateDocument template = notificationTemplateMongoRepository.findByTemplateKey(templateKey)
        .orElse(null);

    String title;
    String content;
    Channel channel;

    if ("CLASS_ANNOUNCEMENT".equals(templateKey)) {
      // Keep private class/group content out of durable notification inboxes.
      title = "New class announcement";
      content = "Open your class to read the announcement.";
      channel = Channel.SYSTEM;
    } else if ("CLASS_LEARNING_ALERT".equals(templateKey)) {
      NotificationContent fixed = com.memap.notificationservice.service.ClassLearningNotificationContent.build(metadata);
      title = fixed.title();
      content = fixed.content();
      channel = Channel.SYSTEM;
    } else if (CommunityNotificationContent.isCommunity(templateKey)) {
      // Fixed wording only: post/reply bodies and moderation reasons stay out of the inbox.
      NotificationContent fixed = CommunityNotificationContent.build(templateKey, metadata)
          .orElse(new NotificationContent("Community update", "Open the community to see what is new."));
      title = fixed.title();
      content = fixed.content();
      channel = Channel.SYSTEM;
    } else if (template == null) {
      title = templateKey;
      content = metadataJson != null ? metadataJson : "";
      channel = Channel.SYSTEM;
    } else {
      title = renderTemplate(template.getTitle(), metadata);
      content = renderTemplate(template.getContent(), metadata);
      channel = template.getChannel() != null ? template.getChannel() : Channel.SYSTEM;
    }

    Notification notification = Notification.create(
        title,
        content,
        originService,
        receiverUserId,
        channel,
        referenceType,
        referenceId,
        deduplicationId);

    var document = NotificationPersistenceMapper.toDocument(notification);
    com.memap.notificationservice.repository.document.NotificationDocument savedDocument;
    if ("CLASS_LEARNING_ALERT".equals(templateKey)) {
      document.setId(deduplicationId);
      try { savedDocument = notificationMongoRepository.insert(document); }
      catch (org.springframework.dao.DuplicateKeyException duplicate) { acknowledge(messageId); return; }
    } else {
      savedDocument = notificationMongoRepository.save(document);
    }
    Notification saved = NotificationPersistenceMapper.toDomain(savedDocument);

    NotificationPushEvent pushEvent = new NotificationPushEvent(
        saved.getId(),
        saved.getReceiver(),
        saved.getTitle(),
        saved.getContent(),
        templateKey,
        saved.getCreatedAt() != null ? saved.getCreatedAt() : Instant.now(),
        saved.getReferenceId(),
        saved.getReferenceType());

    notificationPubSubPublisher.publish(pushEvent);
    log.info("Stream message {} processed: notificationId={}, receiverId={}, eventType={}", messageId, pushEvent.notificationId(), pushEvent.receiverId(), templateKey);
    acknowledge(messageId);
  }

  private static String deduplicationId(String templateKey, Map<String, String> metadata, String messageId) {
    String eventId = metadata.get("eventId");
    if (!StringUtils.hasText(eventId)) {
      return messageId;
    }
    if ("CLASS_ANNOUNCEMENT".equals(templateKey)) {
      return "class-announcement:" + eventId;
    }
    if ("CLASS_LEARNING_ALERT".equals(templateKey)) {
      return "class-learning-alert:" + eventId;
    }
    if ("ROADMAP_UPDATED".equals(templateKey)) {
      return "roadmap_updated:" + eventId;
    }
    if (CommunityNotificationContent.isCommunity(templateKey)) {
      return "community:" + eventId;
    }
    return messageId;
  }

  private void acknowledge(String messageId) {
    stringRedisTemplate.opsForStream().acknowledge(
        streamProperties.getStreamName(),
        streamProperties.getGroupName(),
        messageId);
  }

  private String getValue(Map<Object, Object> rawValues, String key) {
    Object value = rawValues.get(key);
    return value != null ? value.toString() : null;
  }

  private Map<String, String> parseMetadata(String metadataJson) {
    if (!StringUtils.hasText(metadataJson)) {
      return Collections.emptyMap();
    }

    try {
      Map<String, Object> rawMap = objectMapper.readValue(metadataJson, new TypeReference<Map<String, Object>>() {
      });
      Map<String, String> stringMap = new HashMap<>();
      for (Map.Entry<String, Object> entry : rawMap.entrySet()) {
        stringMap.put(entry.getKey(), entry.getValue() != null ? entry.getValue().toString() : "");
      }
      return stringMap;
    } catch (Exception ex) {
      log.warn("Invalid metadata JSON '{}': {}", metadataJson, ex.getMessage());
      return Collections.emptyMap();
    }
  }

  private String renderTemplate(String template, Map<String, String> metadata) {
    if (!StringUtils.hasText(template)) {
      return "";
    }
    if (metadata == null || metadata.isEmpty()) {
      return template;
    }

    String result = template;
    for (Map.Entry<String, String> entry : metadata.entrySet()) {
      result = result.replace("{{" + entry.getKey() + "}}", entry.getValue());
    }
    return result;
  }
}
