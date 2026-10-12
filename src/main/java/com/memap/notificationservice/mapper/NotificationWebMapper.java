package com.memap.notificationservice.mapper;

import com.memap.notificationservice.dto.NotificationResponse;
import com.memap.notificationservice.dto.NotificationResponseDto;
import com.memap.notificationservice.dto.SendNotificationCommand;
import com.memap.notificationservice.dto.SendNotificationRequest;

public class NotificationWebMapper {

  private NotificationWebMapper() {
  }

  public static SendNotificationCommand toCommand(SendNotificationRequest request, String sender) {
    return new SendNotificationCommand(
        request.title(),
        request.content(),
        sender,
        request.receiver(),
        request.channel());
  }

  public static NotificationResponseDto toDto(NotificationResponse response) {
    return new NotificationResponseDto(
        response.id(),
        response.title(),
        response.content(),
        response.sender(),
        response.receiver(),
        response.channel(),
        response.read(),
        response.readAt(),
        response.createdAt(),
        response.referenceId(),
        response.referenceType(),
        response.eventType());
  }
}
