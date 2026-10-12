package com.memap.notificationservice.controller;

import com.memap.notificationservice.dto.ApiResponse;
import com.memap.notificationservice.dto.NotificationResponse;
import com.memap.notificationservice.dto.NotificationResponseDto;
import com.memap.notificationservice.dto.SendNotificationCommand;
import com.memap.notificationservice.dto.SendNotificationRequest;
import com.memap.notificationservice.mapper.NotificationWebMapper;
import com.memap.notificationservice.service.GetNotificationService;
import com.memap.notificationservice.service.MarkAsReadService;
import com.memap.notificationservice.service.SendNotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final SendNotificationService sendNotificationUseCase;
    private final GetNotificationService getNotificationUseCase;
    private final MarkAsReadService markAsReadUseCase;

    @PostMapping
    public ApiResponse<NotificationResponseDto> send(
            @RequestBody @Valid SendNotificationRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        SendNotificationCommand command = NotificationWebMapper.toCommand(request, jwt.getSubject());
        NotificationResponse response = sendNotificationUseCase.send(command);
        return ApiResponse.<NotificationResponseDto>builder()
                .result(NotificationWebMapper.toDto(response))
                .build();
    }

    @GetMapping
    public ApiResponse<Page<NotificationResponseDto>> getByReceiver(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Jwt jwt) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        Page<NotificationResponseDto> result = getNotificationUseCase
                .getByReceiver(jwt.getSubject(), pageable)
                .map(NotificationWebMapper::toDto);
        return ApiResponse.<Page<NotificationResponseDto>>builder()
                .result(result)
                .build();
    }

    @GetMapping("/{id}")
    public ApiResponse<NotificationResponseDto> getById(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {
        NotificationResponse response = getNotificationUseCase.getById(id, jwt.getSubject());
        return ApiResponse.<NotificationResponseDto>builder()
                .result(NotificationWebMapper.toDto(response))
                .build();
    }

    @PatchMapping("/{id}/read")
    public ApiResponse<Void> markAsRead(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {
        markAsReadUseCase.markAsRead(id, jwt.getSubject());
        return ApiResponse.<Void>builder()
                .message("Notification marked as read")
                .build();
    }

    @PatchMapping("/{id}/unread")
    public ApiResponse<Void> markAsUnread(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {
        markAsReadUseCase.markAsUnread(id, jwt.getSubject());
        return ApiResponse.<Void>builder()
                .message("Notification marked as unread")
                .build();
    }

    @PatchMapping("/read-all")
    public ApiResponse<Void> markAllAsRead(
            @AuthenticationPrincipal Jwt jwt) {
        markAsReadUseCase.markAllAsRead(jwt.getSubject());
        return ApiResponse.<Void>builder()
                .message("All notifications marked as read")
                .build();
    }
}
