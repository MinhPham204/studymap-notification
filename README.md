# studymap-notification

Notification service of [StudyMap](https://github.com/MinhPham204/studymap-platform), a learning platform built around visual roadmaps. It turns events from the other services into in-app notifications and delivers them to the browser in real time.

**Stack:** Java 21 · Spring Boot 3.5.4 · Redis Streams and Pub/Sub · MongoDB · RabbitMQ · Server-Sent Events

## Features

- **Event-driven.** Other services only publish an event; this service builds the text, stores the notification and delivers it.
- **Live delivery over SSE.** A user can have several tabs open. Redis Pub/Sub passes each notification to the service instance that holds the connection.
- **Retries and dead letters.** A failed event is retried. After three attempts it moves to a dead-letter stream with the failure reason.
- **No duplicates on redelivery.** The stream message ID is saved with the notification and checked before a new one is created.
- **Connections close with the account.** When an admin disables a user, their open streams are closed.

Events cover shared and completed roadmaps, AI generation results, class announcements and deadlines, community replies and moderation, account changes and expired subscriptions.

## How it works

```mermaid
flowchart LR
    Services[Other services] -->|notification_stream| Consumer[Stream consumer]
    Payment[studymap-payment] -->|RabbitMQ| Listener[Payment listener]
    Consumer & Listener --> Mongo[(MongoDB)]
    Consumer & Listener -->|Pub/Sub| SSE[SSE connections]
    Consumer -.->|after 3 failures| DLQ[(Dead-letter stream)]
    SSE --> Browser
```

Live delivery is not replayed. After a reconnect, the client loads missed notifications through the REST API.

## API

Base URL: `http://localhost:8091/notification`, or `http://localhost:8090/notification` through the [gateway](https://github.com/MinhPham204/studymap-gateway).

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/v1/notifications` | Notifications of the current user |
| `GET` | `/api/v1/notifications/{id}` | One notification |
| `PATCH` | `/api/v1/notifications/{id}/read`, `/unread` | Change the read state |
| `PATCH` | `/api/v1/notifications/read-all` | Mark all as read |
| `GET` | `/api/v1/notifications/stream` | SSE stream |
| `POST` | `/api/v1/notifications` | Send a notification as the current user |
| `POST` | `/api/v1/notifications/internal` | Send by event type; internal API key |

Listen from a browser:

```javascript
const stream = new EventSource(
  `http://localhost:8090/notification/api/v1/notifications/stream?token=${encodeURIComponent(accessToken)}`
);
stream.addEventListener("notification", (event) => console.log(JSON.parse(event.data)));
```

### Publishing an event

Add an entry to the `notification_stream` Redis stream:

| Field | Meaning |
| --- | --- |
| `template_key` | Event type, for example `ROADMAP_SHARED` |
| `receiver_user_id` | Keycloak ID of the recipient |
| `origin_service` | Service that sends the event |
| `reference_type`, `reference_id` | Optional link to a roadmap, class or post |
| `metadata` | JSON object with the values used in the text |

Full models are in Swagger UI: http://localhost:8091/notification/swagger-ui.html

## Configuration

Copy `.env.example` to `.env`. The main variables are:

| Variable | Default / purpose |
| --- | --- |
| `MONGODB_URI` | `mongodb://localhost:27017/notification-db?directConnection=true` |
| `MONGODB_INITIALIZE_ON_STARTUP` | `true`; creates indexes and adds missing templates |
| `REDIS_HOST`, `REDIS_PORT` | `localhost`, `6382` |
| `INTERNAL_API_KEY` | Key expected on the internal endpoint |
| `STREAM_NAME`, `GROUP_NAME` | `notification_stream`, `notification_group` |
| `CONSUMER_NAME` | `notification-service-1`; must be different for each instance |
| `MAX_RETRIES`, `IDLE_THRESHOLD_MS` | `3`, `30000` |
| `DLQ_STREAM_NAME`, `DLQ_MAX_LEN` | `notification_stream_dlq`, `1000` |
| `SSE_TIMEOUT_MS` | `300000` |

## Run

With the whole stack, follow the [platform setup guide](https://github.com/MinhPham204/studymap-platform#getting-started). To run only this service you need Java 21, MongoDB, Redis and RabbitMQ:

```bash
./mvnw spring-boot:run   # ./mvnw.cmd on Windows
./mvnw test
```

Integration tests use Testcontainers and need Docker.

Health: http://localhost:8091/notification/actuator/health

## Project structure

```text
src/main/java/com/memap/notificationservice/
├── controller/       # REST, SSE and internal endpoints
├── service/          # Content, storage, read state, payment events
├── service/stream/   # Stream consumer and recovery worker
├── sse/              # Connections, Redis fan-out, disabled accounts
├── repository/       # MongoDB and startup templates
└── config/           # Security, Redis, RabbitMQ
docs/                 # Architecture and message flows
```
