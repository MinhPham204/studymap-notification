package com.memap.notificationservice.repository.mapper;

import com.memap.notificationservice.model.Notification;
import com.memap.notificationservice.repository.document.NotificationDocument;

import java.time.Instant;

public class NotificationPersistenceMapper {

  private NotificationPersistenceMapper() {
  }

  public static NotificationDocument toDocument(Notification notification) {
    NotificationDocument document = NotificationDocument.builder()
        .id(notification.getId())
        .title(notification.getTitle())
        .content(notification.getContent())
        .sender(notification.getSender())
        .receiver(notification.getReceiver())
        .channel(notification.getChannel())
        .read(notification.isRead())
        .readAt(notification.getReadAt())
        .referenceId(notification.getReferenceId())
        .referenceType(notification.getReferenceType())
        .streamMessageId(notification.getStreamMessageId())
        .build();
    document.setCreatedAt(notification.getCreatedAt() != null ? notification.getCreatedAt() : Instant.now());
    return document;
  }

  public static Notification toDomain(NotificationDocument document) {
    return Notification.reconstitute(
        document.getId(),
        document.getTitle(),
        document.getContent(),
        document.getSender(),
        document.getReceiver(),
        document.getChannel(),
        document.isRead(),
        document.getReadAt(),
        document.getCreatedAt(),
        document.getReferenceId(),
        document.getReferenceType(),
        document.getStreamMessageId());
  }
}
