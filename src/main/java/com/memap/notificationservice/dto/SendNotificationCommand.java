package com.memap.notificationservice.dto;

import com.memap.notificationservice.model.Channel;

public record SendNotificationCommand(
    String title,
    String content,
    String sender,
    String receiver,
    Channel channel) {
}
