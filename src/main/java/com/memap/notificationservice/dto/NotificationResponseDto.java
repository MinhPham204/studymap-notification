package com.memap.notificationservice.dto;

import com.memap.notificationservice.model.Channel;

import java.time.Instant;

public record NotificationResponseDto(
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
}
