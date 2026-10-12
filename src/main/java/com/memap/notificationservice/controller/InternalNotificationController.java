package com.memap.notificationservice.controller;

import com.memap.notificationservice.dto.ApiResponse;
import com.memap.notificationservice.dto.InternalNotificationRequest;
import com.memap.notificationservice.dto.NotificationResponse;
import com.memap.notificationservice.dto.NotificationResponseDto;
import com.memap.notificationservice.mapper.NotificationWebMapper;
import com.memap.notificationservice.service.SendNotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications/internal")
@RequiredArgsConstructor
public class InternalNotificationController {

  private final SendNotificationService sendNotificationService;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<NotificationResponseDto> receive(@RequestBody @Valid InternalNotificationRequest request) {
    NotificationResponse response = sendNotificationService.sendInternal(request);
    return ApiResponse.<NotificationResponseDto>builder()
        .result(NotificationWebMapper.toDto(response))
        .build();
  }
}
