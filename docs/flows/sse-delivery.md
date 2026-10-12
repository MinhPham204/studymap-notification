# Flow: SSE Real-Time Delivery

Real-time flow combining Redis Pub/Sub and SSE.

## Sequence (ASCII)

```text
(1) Browser opens stream
Browser -> SseNotificationController.stream (JWT)
  -> SseConnectionManager.register(userId, emitter)
  -> RedisMessageListenerContainer.addMessageListener(user_notif:userId)
  -> keep connection alive

(2) Internal event is produced
Internal Service -> InternalNotificationController.receive (X-Internal-Api-Key)
  -> SendNotificationService.sendInternal
  -> NotificationContentBuilder.build(eventType, metadata)
  -> NotificationMongoRepository.save
  -> NotificationPubSubPublisher.publish(event)
  -> Redis channel: user_notif:userId

(3) Redis message fan-out to SSE
Redis -> SseRedisSubscriber.onMessage
  -> deserialize NotificationPushEvent
  -> SseConnectionManager.send(userId, event)
  -> SseEmitter sends event name: notification
  -> Browser receives update
```

## Connection Lifecycle

- `onCompletion`, `onTimeout`, `onError` cleanup:
  - remove emitter from `SseConnectionManager`
  - remove Redis topic listener
- Heartbeat every 30s from `sendHeartbeat()` to keep stream active.
