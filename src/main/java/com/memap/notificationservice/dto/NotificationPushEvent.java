package com.memap.notificationservice.dto;

import java.time.Instant;

public record NotificationPushEvent(
    String notificationId,
    String receiverId,
    String title,
    String content,
    String eventType,
    Instant createdAt,
    String referenceId,
    String referenceType) {
}
