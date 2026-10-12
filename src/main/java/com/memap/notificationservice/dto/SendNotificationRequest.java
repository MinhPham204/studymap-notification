package com.memap.notificationservice.dto;

import com.memap.notificationservice.model.Channel;
import jakarta.validation.constraints.NotBlank;

public record SendNotificationRequest(
    @NotBlank(message = "Title is required") String title,
    String content,
    @NotBlank(message = "Receiver is required") String receiver,
    Channel channel) {
}
