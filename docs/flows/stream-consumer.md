# Flow: Redis Stream Consumer Pipeline

Cross-service event delivery via Redis Streams — profile-service and any upstream publisher
→ notification-service consumer → MongoDB → SSE push.

Implemented: 2026-05-01

---

## Overview

```text
Upstream Service (e.g. profile-service)
  |
  | XADD notification_stream * template_key PROFILE_WELCOME ...
  v
Redis Stream: notification_stream
  |
  | XREADGROUP GROUP notification_group notification-service-1 COUNT 10 BLOCK 2000 ...
  v
NotificationStreamConsumer.pollLoop()
  |
  | processMessage(record)
  v
+------------------------------------------------------------+
| 1. Validate template_key  (AppException -> XACK + skip)    |
| 2. Validate receiver_user_id  (blank -> XACK + skip)       |
| 3. Idempotency: existsByStreamMessageId? -> XACK + skip    |
| 4. Resolve NotificationTemplate from MongoDB               |
| 5. Parse metadata JSON -> Map<String,String>               |
| 6. Render title + content via NotificationContentBuilder   |
| 7. Persist Notification (with streamMessageId)             |
| 8. Publish NotificationPushEvent to Redis Pub/Sub          |
| 9. XACK message                                            |
+------------------------------------------------------------+
  |                            |
  v                            v
MongoDB (notifications)    Redis Pub/Sub channel
                               |
                               v
                         SseRedisSubscriber
                               |
                               v
                         SseConnectionManager
                               |
                               v
                         SSE EventSource (browser)
```

---

## Stream Message Format

```
XADD notification_stream * \
  template_key      PROFILE_WELCOME \
  origin_service    profile-service \
  receiver_user_id  <userId> \
  reference_type    USER \
  reference_id      <userId> \
  metadata          '{"name":"Alice"}'
```

| Field              | Required | Description                                 |
| ------------------ | -------- | ------------------------------------------- |
| `template_key`     | yes      | `NotificationEventType` enum name           |
| `origin_service`   | no       | Publishing service name (audit only)        |
| `receiver_user_id` | yes      | Target user ID                              |
| `reference_type`   | no       | Domain entity type (e.g. `USER`, `ROADMAP`) |
| `reference_id`     | no       | Domain entity ID                            |
| `metadata`         | no       | JSON string of `{{key}}` placeholder values |

---

## Consumer Configuration

Externalized via `application.yaml` under `notification.stream.*`:

| Property          | Default                   | Env override    |
| ----------------- | ------------------------- | --------------- |
| `streamName`      | `notification_stream`     | `STREAM_NAME`   |
| `groupName`       | `notification_group`      | `GROUP_NAME`    |
| `consumerName`    | `notification-service-1`  | `CONSUMER_NAME` |
| `maxRetries`      | `3`                       | —               |
| `idleThresholdMs` | `60000`                   | —               |
| `dlqStreamName`   | `notification_stream_dlq` | —               |
| `dlqMaxLen`       | `1000`                    | —               |

---

## Startup Initialization

`RedisStreamInitializer` (implements `ApplicationRunner`) issues:

```
XGROUP CREATE <streamName> <groupName> $ MKSTREAM
```

on startup. If the group already exists (`BUSYGROUP`), the error is silently swallowed
(walks the full cause chain to detect the wrapped `RedisBusyException`).

---

## Recovery Worker

`StreamRecoveryWorker` runs every 60 s (Spring `@Scheduled`):

```text
XPENDING <streamName> <groupName> - + 100
  |
  | filter: idleTimeMs > idleThresholdMs
  |
  +-- deliveryCount <= maxRetries
  |     XCLAIM + reprocess via consumer.processMessage()
  |     log WARN (messageId, idleMs)
  |
  +-- deliveryCount > maxRetries  (dead-letter)
        XADD <dlqStreamName> MAXLEN <dlqMaxLen> * {original fields + failure_reason + original_id}
        XACK original message
        log ERROR
```

---

## Idempotency

`Notification.streamMessageId` is stored in MongoDB indexed as `unique + sparse`.
Before persisting, `notificationMongoRepository.existsByStreamMessageId(msgId)` is checked.
If `true` the message is `XACK`d and skipped — duplicate delivery is safe.

---

## Supported Event Types

Seeded templates (15 total after this change):

| `template_key`             | Title template                       |
| -------------------------- | ------------------------------------ |
| `PROFILE_WELCOME`          | Welcome to StudyMap, {{name}}!          |
| `ROADMAP_SHARED`           | {{sender}} shared a roadmap with you |
| `ROADMAP_PUBLISHED`        | Roadmap published                    |
| `ROADMAP_COMPLETED`        | Roadmap completed                    |
| `ROADMAP_STEP_COMPLETED`   | Step completed                       |
| `ASSIGNMENT_SUBMITTED`     | Assignment submitted                 |
| `ASSIGNMENT_GRADED`        | Assignment graded                    |
| `PAYMENT_SUCCESS`          | Payment successful                   |
| `PAYMENT_FAILED`           | Payment failed                       |
| `SUBSCRIPTION_ACTIVATED`   | Subscription activated               |
| `SUBSCRIPTION_EXPIRED`     | Subscription expired                 |
| `PASSWORD_CHANGED`         | Your password was changed            |
| `PASSWORD_RESET_REQUESTED` | Password reset requested             |
| `ROADMAP_ROLE_ASSIGNED`    | Your role on a roadmap was updated   |
| `ROADMAP_ACCESS_REMOVED`   | Your access to a roadmap was removed |
