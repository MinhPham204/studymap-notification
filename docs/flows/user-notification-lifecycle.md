# Flow: User Notification Lifecycle (Push -> Receive -> Read -> Done)

End-to-end user workflow from server push delivery to user acknowledgement.

## What "mark done" means in this service

There is no separate "DONE" status field in the current domain model.
In this service, "mark done" is represented by marking the notification as read:

- Single item done: `PATCH /api/v1/notifications/{id}/read`
- Bulk done: `PATCH /api/v1/notifications/read-all`

## End-to-End Sequence (ASCII)

```text
PART A: Server pushes a notification to a connected user

Internal Service
  |
  | POST /api/v1/notifications/internal
  | (X-Internal-Api-Key, eventType, receiverId, metadata)
  v
InternalNotificationController.receive
  |
  v
SendNotificationService.sendInternal
  |
  | 1) Resolve event type and render template content
  | 2) Persist notification in MongoDB
  | 3) Publish NotificationPushEvent to Redis channel user_notif:{receiverId}
  v
Redis Pub/Sub
  |
  v
SseRedisSubscriber.onMessage
  |
  v
SseConnectionManager.send(userId, event)
  |
  v
Browser EventSource receives SSE event "notification"


PART B: User receives and opens notification list

Browser
  |
  | GET /api/v1/notifications?page=0&size=20&sortBy=createdAt&sortDir=desc
  v
NotificationController.getByReceiver
  |
  v
GetNotificationService.getByReceiver(userId, pageable)
  |
  v
NotificationMongoRepository.findByReceiver(userId, pageable)
  |
  v
ApiResponse<Page<NotificationResponseDto>>


PART C: User marks one notification done (read)

Browser
  |
  | PATCH /api/v1/notifications/{id}/read
  v
NotificationController.markAsRead
  |
  v
MarkAsReadService.markAsRead(id, userId)
  |
  | 1) Load notification by id
  | 2) Verify receiver == userId
  | 3) Set read=true and readAt=now (if readAt was null)
  | 4) Save document
  v
ApiResponse<Void> message: "Notification marked as read"


PART D: User marks all notifications done (read-all)

Browser
  |
  | PATCH /api/v1/notifications/read-all
  v
NotificationController.markAllAsRead
  |
  v
MarkAsReadService.markAllAsRead(userId)
  |
  | 1) Query unread notifications for user
  | 2) markAsRead() on each
  | 3) saveAll(...)
  v
ApiResponse<Void> message: "All notifications marked as read"
```

## Data State Changes

- On creation/push: `read=false`, `readAt=null`
- On mark single done/read: `read=true`, `readAt` set once
- On mark unread (if used): `PATCH /api/v1/notifications/{id}/unread` sets `read=false`, `readAt=null`

## Important Behavior Notes

- Ownership is enforced for read/unread operations (`receiver` must match JWT subject).
- If no active SSE connection exists, push delivery is skipped, but notification remains persisted and can be fetched via REST.
- Internal push flow requires `X-Internal-Api-Key` validation before controller logic.
