package com.memap.notificationservice.service;

import com.memap.notificationservice.dto.InternalNotificationRequest;
import com.memap.notificationservice.dto.NotificationPushEvent;
import com.memap.notificationservice.dto.NotificationResponse;
import com.memap.notificationservice.dto.SendNotificationCommand;
import com.memap.notificationservice.model.Channel;
import com.memap.notificationservice.model.Notification;
import com.memap.notificationservice.model.NotificationEventType;
import com.memap.notificationservice.repository.NotificationMongoRepository;
import com.memap.notificationservice.repository.mapper.NotificationPersistenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class SendNotificationService {

  private final NotificationMongoRepository mongoRepository;
  private final NotificationContentBuilder contentBuilder;
  private final NotificationPubSubPublisher pubSubPublisher;

  public NotificationResponse send(SendNotificationCommand command) {
    Notification notification = Notification.create(
        command.title(),
        command.content(),
        command.sender(),
        command.receiver(),
        command.channel());
    var saved = mongoRepository.save(NotificationPersistenceMapper.toDocument(notification));
    return NotificationResponse.from(NotificationPersistenceMapper.toDomain(saved));
  }

  public NotificationResponse sendInternal(InternalNotificationRequest request) {
    NotificationEventType eventType = NotificationEventType.from(request.eventType());
    Map<String, Object> metadata = request.metadata() == null ? Map.of() : request.metadata();
    String deduplicationId = StringUtils.hasText(request.eventId()) ? "event:" + request.eventId() : null;
    if (deduplicationId != null) {
      var existing = mongoRepository.findByStreamMessageId(deduplicationId);
      if (existing.isPresent()) {
        return NotificationResponse.from(NotificationPersistenceMapper.toDomain(existing.get()), eventType.name());
      }
    }
    NotificationContent content = contentBuilder.build(eventType, metadata);

    String referenceType = (String) metadata.get("referenceType");
    String referenceId = (String) metadata.get("referenceId");

    Notification notification = Notification.create(
        content.title(),
        content.content(),
        request.senderId(),
        request.receiverId(),
        Channel.SYSTEM,
        referenceType,
        referenceId,
        deduplicationId);

    var document = NotificationPersistenceMapper.toDocument(notification);
    com.memap.notificationservice.repository.document.NotificationDocument saved;
    try {
      saved = mongoRepository.save(document);
    } catch (DuplicateKeyException duplicate) {
      if (deduplicationId == null) throw duplicate;
      saved = mongoRepository.findByStreamMessageId(deduplicationId).orElseThrow(() -> duplicate);
      return NotificationResponse.from(NotificationPersistenceMapper.toDomain(saved), eventType.name());
    }
    NotificationResponse response = NotificationResponse.from(
        NotificationPersistenceMapper.toDomain(saved),
        eventType.name());

    NotificationPushEvent pushEvent = new NotificationPushEvent(
        response.id(),
        response.receiver(),
        response.title(),
        response.content(),
        eventType.name(),
        response.createdAt(),
        response.referenceId(),
        response.referenceType());
    pubSubPublisher.publish(pushEvent);

    return response;
  }
}
