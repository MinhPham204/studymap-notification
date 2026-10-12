# DTOs

Package: `com.memap.notificationservice.dto`

## DTO Relationship (ASCII)

```text
SendNotificationRequest --mapped by NotificationWebMapper--> SendNotificationCommand
SendNotificationService --> NotificationResponse --mapped--> NotificationResponseDto
SendNotificationService(sendInternal) --> NotificationPushEvent --> Redis/SSE
All controller responses wrapped in ApiResponse<T>
```

## API Envelope

### ApiResponse<T>

- `code` (default `1000`)
- `message`
- `result`

## Requests

### SendNotificationRequest

- `title` (`@NotBlank`)
- `content`
- `receiver` (`@NotBlank`)
- `channel`

### InternalNotificationRequest

- `eventType` (`@NotBlank`)
- `receiverId` (`@NotBlank`)
- `senderId`
- `metadata` (`Map<String, Object>`)

## Command

### SendNotificationCommand

- `title`, `content`, `sender`, `receiver`, `channel`

## Responses

### NotificationResponse

- `id`, `title`, `content`, `sender`, `receiver`, `channel`, `read`, `readAt`, `createdAt`
- Static mapper: `from(Notification)`

### NotificationResponseDto

- `id`, `title`, `content`, `sender`, `receiver`, `channel`, `read`, `readAt`, `createdAt`

## Push Event

### NotificationPushEvent

- `notificationId`
- `receiverId`
- `title`
- `content`
- `eventType`
- `createdAt`
