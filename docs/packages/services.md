# Services

Packages: `com.memap.notificationservice.service`, `com.memap.notificationservice.sse`

## Service Diagram (ASCII)

```text
+-------------------------+
| SendNotificationService |
+-------------------------+
 | uses               | uses
 v                    v
+---------------------+   +--------------------------+
| NotificationContent |   | NotificationPubSub       |
| Builder             |   | Publisher                |
+---------------------+   +--------------------------+
 |                              |
 v                              v
(template render)          Redis channel publish

+----------------------+      +-----------------------+
| GetNotificationSvc   | ---> | NotificationMongoRepo |
+----------------------+      +-----------------------+

+----------------------+      +-----------------------+
| MarkAsReadService    | ---> | NotificationMongoRepo |
+----------------------+      +-----------------------+

+----------------------+      +----------------------+
| SseRedisSubscriber   | ---> | SseConnectionManager |
+----------------------+      +----------------------+
```

## SendNotificationService

- `send(SendNotificationCommand)`
  - Creates `Notification` domain object
  - Persists to MongoDB
  - Returns `NotificationResponse`

- `sendInternal(InternalNotificationRequest)`
  - Parses `NotificationEventType`
  - Builds content from template + metadata
  - Creates and persists notification (channel `SYSTEM`)
  - Publishes `NotificationPushEvent` to Redis Pub/Sub

## GetNotificationService

- `getById(id, userId)`
  - Loads by ID, maps to domain, enforces ownership
  - Throws `NOTIFICATION_NOT_FOUND` on missing/mismatch

- `getByReceiver(userId, pageable)`
  - Returns paginated notifications for receiver

## MarkAsReadService

- `markAsRead(notificationId, userId)`
- `markAsUnread(notificationId, userId)`
- `markAllAsRead(userId)`

Each method verifies receiver ownership and persists updates.

## NotificationContentBuilder

- `build(eventType, metadata)` returns `NotificationContent(title, content)`
- Placeholder syntax: `{{key}}`
- Uses event templates for roadmap/profile/password/AI events

## NotificationPubSubPublisher

- `publish(NotificationPushEvent)`
- Serializes event to JSON
- Publishes to channel: `user_notif:{receiverId}`
- Logs warning on publish/serialization failure

## SseConnectionManager

- `register(userId, emitter)`
- `remove(userId)`
- `send(userId, event)`
- `sendHeartbeat()` every 30s (`@Scheduled`)

Stores active emitters in a concurrent map.

## SseRedisSubscriber

- `onMessage(message, pattern)`
- Reads Redis channel and payload
- Deserializes payload to `NotificationPushEvent`
- Forwards event to `SseConnectionManager.send`

---

## Stream Consumer Package (`service.stream`)

### NotificationStreamConsumer

Polls `notification_stream` via Redis Streams consumer group on a virtual thread.

- `@PostConstruct start()` — launches `Thread.ofVirtual().name("stream-consumer")` running `pollLoop()`
- `pollLoop()` — calls `XREADGROUP GROUP <group> <consumer> COUNT 10 BLOCK 2000 STREAMS <stream> >` in a loop while `running`
- `processMessage(MapRecord<String,Object,Object>)` — full processing pipeline:
  1. Validate `template_key` (skip + XACK on invalid type)
  2. Validate `receiver_user_id` (skip + XACK if blank)
  3. Idempotency check via `existsByStreamMessageId` (skip + XACK if duplicate)
  4. Resolve `NotificationTemplate` from MongoDB
  5. Parse `metadata` JSON → `Map<String,String>`
  6. Render content via `NotificationContentBuilder`
  7. Persist `Notification` with `streamMessageId`, `referenceId`, `referenceType`
  8. Publish `NotificationPushEvent` to Redis Pub/Sub
  9. `XACK`
- NOGROUP race: catches `NOGROUP` error, calls `ensureGroupExists()`, retries once
- `@PreDestroy stop()` — sets `running = false`

### StreamRecoveryWorker

`@Scheduled(fixedDelay = 60_000)` worker that reclaims stuck/unacknowledged messages.

- Calls `XPENDING <stream> <group> - + 100`
- Filters entries where `idleTimeMs > idleThresholdMs`
- Under `maxRetries`: `XCLAIM` and re-process via `consumer.processMessage()`
- Over `maxRetries`: dead-letter via `XADD <dlqStream> MAXLEN <dlqMaxLen> *` with failure metadata, then `XACK`
- Handles NOGROUP by returning early (group not yet created)
