package com.memap.notificationservice.dto;

import com.memap.notificationservice.model.Channel;
import com.memap.notificationservice.model.Notification;

import java.time.Instant;

public record NotificationResponse(
    String id,
    String title,
    String content,
    String sender,
    String receiver,
    Channel channel,
    boolean read,
    Instant readAt,
    Instant createdAt,
    String referenceId,
    String referenceType,
    String eventType) {
  public static NotificationResponse from(Notification notification) {
    return new NotificationResponse(
        notification.getId(),
        notification.getTitle(),
        notification.getContent(),
        notification.getSender(),
        notification.getReceiver(),
        notification.getChannel(),
        notification.isRead(),
        notification.getReadAt(),
        notification.getCreatedAt(),
        notification.getReferenceId(),
        notification.getReferenceType(),
        null);
  }

  public static NotificationResponse from(Notification notification, String eventType) {
    return new NotificationResponse(
        notification.getId(),
        notification.getTitle(),
        notification.getContent(),
        notification.getSender(),
        notification.getReceiver(),
        notification.getChannel(),
        notification.isRead(),
        notification.getReadAt(),
        notification.getCreatedAt(),
        notification.getReferenceId(),
        notification.getReferenceType(),
        eventType);
  }
}
