package com.memap.notificationservice.service.stream;

import com.memap.notificationservice.config.NotificationStreamProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class StreamRecoveryWorker {

  private final StringRedisTemplate stringRedisTemplate;
  private final NotificationStreamProperties streamProperties;
  private final NotificationStreamConsumer consumer;

  @Scheduled(fixedDelay = 60_000)
  public void recoverIdleMessages() {
    String streamName = streamProperties.getStreamName();
    String groupName = streamProperties.getGroupName();

    PendingMessages pendingMessages;
    try {
      pendingMessages = stringRedisTemplate.opsForStream()
          .pending(streamName, groupName, Range.unbounded(), 100);
    } catch (Exception ex) {
      if (isNoGroupError(ex)) {
        log.warn("Consumer group not ready yet, skipping recovery cycle");
        return;
      }
      throw ex;
    }

    if (pendingMessages == null) {
      return;
    }

    for (PendingMessage pendingMessage : pendingMessages) {
      long idleTimeMs = pendingMessage.getElapsedTimeSinceLastDelivery().toMillis();
      if (idleTimeMs <= streamProperties.getIdleThresholdMs()) {
        continue;
      }

      log.warn("Reclaiming idle message {} (idle={}ms)", pendingMessage.getIdAsString(), idleTimeMs);

      List<MapRecord<String, Object, Object>> claimedRecords = stringRedisTemplate.opsForStream().claim(
          streamName,
          groupName,
          streamProperties.getConsumerName(),
          Duration.ofMillis(streamProperties.getIdleThresholdMs()),
          pendingMessage.getId());

      if (claimedRecords == null || claimedRecords.isEmpty()) {
        continue;
      }

      MapRecord<String, Object, Object> record = claimedRecords.getFirst();
      if (pendingMessage.getTotalDeliveryCount() > streamProperties.getMaxRetries()) {
        moveToDlq(record, "max retries exceeded");
        stringRedisTemplate.opsForStream().acknowledge(streamName, groupName, pendingMessage.getId());
        log.error("Message {} moved to DLQ after {} retries", pendingMessage.getIdAsString(),
            pendingMessage.getTotalDeliveryCount());
        continue;
      }

      try {
        consumer.processMessage(record);
      } catch (Exception ex) {
        log.warn("Recovery processing failed for message {}: {}", pendingMessage.getIdAsString(), ex.getMessage());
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

  private void moveToDlq(MapRecord<String, Object, Object> record, String failureReason) {
    Map<String, String> dlqPayload = new LinkedHashMap<>();
    for (Map.Entry<Object, Object> entry : record.getValue().entrySet()) {
      dlqPayload.put(entry.getKey().toString(), entry.getValue() != null ? entry.getValue().toString() : "");
    }
    dlqPayload.put("failure_reason", failureReason);
    dlqPayload.put("original_id", record.getId().getValue());

    stringRedisTemplate.opsForStream()
        .add(StreamRecords.mapBacked(dlqPayload).withStreamKey(streamProperties.getDlqStreamName()));
    stringRedisTemplate.opsForStream().trim(streamProperties.getDlqStreamName(), streamProperties.getDlqMaxLen(), true);
  }
}
