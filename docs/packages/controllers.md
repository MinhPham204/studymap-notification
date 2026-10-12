# Controllers

Package: `com.memap.notificationservice.controller`

## Component Diagram (ASCII)

```text
+--------------------------+
| NotificationController   |
| /api/v1/notifications    |
+--------------------------+
            |
            v
+--------------------------+
| Send/Get/MarkAsRead      |
| Services                 |
+--------------------------+

+-------------------------------+
| InternalNotificationController|
| /api/v1/notifications/internal|
+-------------------------------+
               |
               v
+--------------------------+
| SendNotificationService  |
+--------------------------+

+--------------------------+
| SseNotificationController|
| /api/v1/notifications/   |
| stream                   |
+--------------------------+
      |             |
      v             v
+-------------+   +----------------------+
| SSE Manager |   | Redis Listener Ctnr  |
+-------------+   +----------------------+
```

## NotificationController

Base path: `/api/v1/notifications`

- `POST /api/v1/notifications`
  - Body: `SendNotificationRequest`
  - Auth: JWT
  - Action: create notification via `SendNotificationService.send`

- `GET /api/v1/notifications`
  - Query: `page`, `size`, `sortBy`, `sortDir`
  - Auth: JWT
  - Action: paginated list for current user via `GetNotificationService.getByReceiver`

- `GET /api/v1/notifications/{id}`
  - Auth: JWT
  - Action: fetch one notification via `GetNotificationService.getById`

- `PATCH /api/v1/notifications/{id}/read`
  - Auth: JWT
  - Action: mark one read via `MarkAsReadService.markAsRead`

- `PATCH /api/v1/notifications/{id}/unread`
  - Auth: JWT
  - Action: mark one unread via `MarkAsReadService.markAsUnread`

- `PATCH /api/v1/notifications/read-all`
  - Auth: JWT
  - Action: mark all unread as read via `MarkAsReadService.markAllAsRead`

## InternalNotificationController

Base path: `/api/v1/notifications/internal`

- `POST /api/v1/notifications/internal`
  - Body: `InternalNotificationRequest`
  - Auth: `X-Internal-Api-Key` filter
  - Action: process event notification via `SendNotificationService.sendInternal`

## SseNotificationController

Base path: `/api/v1/notifications`

- `GET /api/v1/notifications/stream`
  - Produces: `text/event-stream`
  - Auth: JWT
  - Action: register SSE emitter and Redis topic listener for current user
