package com.memap.notificationservice.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record InternalNotificationRequest(
    @NotBlank(message = "eventType is required") String eventType,
    @NotBlank(message = "receiverId is required") String receiverId,
    String senderId,
    Map<String, Object> metadata,
    String eventId) {
}
