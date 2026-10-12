# Domain Model

Package: `com.memap.notificationservice.model`

## Domain Diagram (ASCII)

```text
+-------------------------------+
| Notification                  |
|-------------------------------|
| id, title, content            |
| sender, receiver, channel     |
| read, readAt, createdAt       |
+-------------------------------+
| create(...)                   |
| reconstitute(...)             |
| markAsRead()                  |
| markAsUnread()                |
+-------------------------------+
              |
              v
+------------------+
| Channel (enum)   |
| SYSTEM, EMAIL    |
+------------------+
```

## Notification

Core domain entity.

- Factory methods:
  - `create(title, content, sender, receiver, channel)`
  - `reconstitute(id, title, content, sender, receiver, channel, read, readAt, createdAt)`
- State methods:
  - `markAsRead()` sets `read=true`, sets `readAt` if null
  - `markAsUnread()` sets `read=false`, clears `readAt`

## Enums

### Channel

- `SYSTEM`
- `EMAIL`

### NotificationEventType

- `ROADMAP_SHARED`
- `ROADMAP_ADDED_AS_MEMBER`
- `ROADMAP_ROLE_ASSIGNED`
- `ROADMAP_ACCESS_REMOVED`
- `ROADMAP_COMPLETED`
- `PROFILE_WELCOME`
- `PASSWORD_RESET_REQUESTED`
- `PASSWORD_CHANGED`
- `AI_ROADMAP_GENERATED`
- `AI_ROADMAP_GENERATION_FAILED`

Includes `from(String value)` parser that throws `INVALID_EVENT_TYPE` for unknown values.

### NotificationType

- `SYSTEM`, `ROADMAP`, `QUIZ`, `PAYMENT`, `PROFILE`

### NotificationStatus

- `CREATED`, `SENDING`, `SENT`, `RECEIVED`, `FAILED`

`NotificationStatus` is defined but not actively used by current service logic.
