# Notification Service Architecture Overview

## System Purpose

The Notification Service is responsible for creating, storing, and delivering user notifications.
It supports:

- User-initiated notification creation via REST API
- Internal service-to-service event notifications
- **Redis Stream consumer pipeline** — picks up cross-service events from `notification_stream`,
  processes them end-to-end (template render → MongoDB persist → SSE push), with retry and dead-letter
- Real-time push delivery through SSE using Redis Pub/Sub

## Technology Stack

- Java + Spring Boot
- Spring Security (OAuth2 Resource Server, JWT)
- MongoDB (Spring Data MongoDB)
- Redis Pub/Sub (Lettuce) — SSE fan-out
- **Redis Streams (Lettuce)** — cross-service event consumer, recovery, DLQ
- SSE (`SseEmitter`)
- OpenAPI/Swagger
- Maven

## High-Level Architecture (ASCII)

```text
+-------------------+      +--------------------------+
| Browser / Client  | ---> | API Gateway              |
+-------------------+      +--------------------------+
                                   |
                                   v
                     +-------------------------------------+
                     | Notification Service                |
                     |                                     |
                     |  +-------------------------------+  |
                     |  | Controllers                   |  |
                     |  | - NotificationController      |  |
                     |  | - InternalNotificationCtrl    |  |
                     |  | - SseNotificationController   |  |
                     |  +-------------------------------+  |
                     |                |                    |
                     |                v                    |
                     |  +-------------------------------+  |
                     |  | Services                      |  |
                     |  | - Send/Get/MarkAsRead        |  |
                     |  | - ContentBuilder             |  |
                     |  | - PubSubPublisher            |  |
                     |  | - StreamConsumer (async)     |  |
                     |  | - StreamRecoveryWorker       |  |
                     |  +-------------------------------+  |
                     |          |               |          |
                     +----------|---------------|----------+
                                |               |
                                v               v
                         +-------------+   +----------------+
                         | MongoDB     |   | Redis          |
                         +-------------+   | - Pub/Sub      |
                                           | - Streams      |
                                           +----------------+
                                                 |
                               Pub/Sub fan-out   |  Stream events (XREADGROUP)
                                    |            |  consumed by StreamConsumer
                                    v            v
                         +--------------------+  +----------------------------+
                         | SSE ConnectionMgr  |  | notification_stream        |
                         +--------------------+  | (profile-service, future)  |
                                 |               +----------------------------+
                                 v
                           +-----------+
                           | EventSource|
                           +-----------+
```

## Ingestion Paths

| Path                    | Source                         | Transport           | Status   |
| ----------------------- | ------------------------------ | ------------------- | -------- |
| REST (user-initiated)   | Browser/client                 | HTTP POST           | Active   |
| Internal API            | roadmap-service (OutboxWorker) | HTTP POST + API key | Active   |
| Redis Stream consumer   | profile-service, future svcs   | Redis Streams       | Active   |
| Roadmap stream (future) | roadmap-service migration      | Redis Streams       | Deferred |
| Email delivery (future) | Any event type                 | SMTP/provider       | Deferred |

## Package Map

- `controller`: REST + SSE endpoints
- `service`: business logic and notification orchestration
- `service.stream`: Redis Stream consumer, recovery worker, stream properties
- `sse`: connection management and Redis subscriber
- `repository`: MongoDB repository interfaces
- `repository.document`: MongoDB document schemas
- `repository.mapper`: domain/document mappers
- `repository.init`: startup indexes + template seeding
- `model`: domain objects and enums
- `dto`: request/response/event payloads
- `mapper`: web mapping utilities
- `config`: Redis/Mongo/OpenAPI configuration, stream initializer
- `config.security`: security filter chain + auth helpers
- `exception`: error codes and centralized exception handling

## Key Flows

- Send Notification: [docs/flows/send-notification.md](./flows/send-notification.md)
- SSE Delivery: [docs/flows/sse-delivery.md](./flows/sse-delivery.md)
- Internal API: [docs/flows/internal-api.md](./flows/internal-api.md)
