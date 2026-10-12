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
import org.springframework.stereotype.Service;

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
    NotificationContent content = contentBuilder.build(eventType, request.metadata());

    String referenceType = (String) request.metadata().get("referenceType");
    String referenceId = (String) request.metadata().get("referenceId");

    Notification notification = Notification.create(
        content.title(),
        content.content(),
        request.senderId(),
        request.receiverId(),
        Channel.SYSTEM,
        referenceType,
        referenceId,
        null);

    var saved = mongoRepository.save(NotificationPersistenceMapper.toDocument(notification));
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
