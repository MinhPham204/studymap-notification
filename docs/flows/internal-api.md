# Flow: Internal API Notification

Service-to-service flow for `POST /api/v1/notifications/internal`.

## Sequence (ASCII)

```text
Internal Service
  |
  | POST /api/v1/notifications/internal
  | Header: X-Internal-Api-Key
  | Body: InternalNotificationRequest
  v
InternalApiKeyFilter
  |
  | validate key against notification.internal.api-key
  |-- invalid -> 403 (code 6001)
  |-- valid   -> continue
  v
InternalNotificationController.receive
  |
  v
SendNotificationService.sendInternal
  |
  | NotificationEventType.from(eventType)
  | NotificationContentBuilder.build(...)
  | Notification.create(channel=SYSTEM)
  | NotificationMongoRepository.save
  | NotificationPubSubPublisher.publish(NotificationPushEvent)
  v
Redis channel user_notif:receiverId
  |
  v
ApiResponse<NotificationResponseDto> (201 Created)
```

## Notes

- `eventType` must map to `NotificationEventType`, otherwise `INVALID_EVENT_TYPE`.
- Content templates use `{{key}}` placeholders populated from `metadata`.
- Persistence happens before publish.
