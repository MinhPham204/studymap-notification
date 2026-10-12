# Flow: Send Notification

User-driven flow for `POST /api/v1/notifications`.

## Sequence (ASCII)

```text
Client
  |
  | POST /api/v1/notifications (JWT, SendNotificationRequest)
  v
NotificationController
  |
  | map request + jwt.subject -> SendNotificationCommand
  v
SendNotificationService.send
  |
  | Notification.create(...)
  | map domain -> NotificationDocument
  v
NotificationMongoRepository.save
  |
  v
MongoDB (notifications)
  |
  | saved document
  v
SendNotificationService -> NotificationResponse
  |
  | map to NotificationResponseDto
  v
NotificationController -> ApiResponse<NotificationResponseDto>
```

## Notes

- Sender is always taken from JWT subject.
- Ownership checks happen in read/update flows, not during send.
- This flow persists to MongoDB and returns response; no Redis publish in `send(...)`.
