# Notification Service

StudyMap's notification service persists notifications in MongoDB, manages read state, consumes Redis Stream events, and delivers live updates through Redis Pub/Sub and Server-Sent Events (SSE).

HTTP port: **8091**; context path: **`/notification`**. The application/Compose service is `notification-service`; the existing source repository and directory are spelled **`notification-serice`** (missing the `v` in `service`).

This README was checked against the current source on 2026-10-22. Package and flow documentation is available in [docs/README.md](docs/README.md).

## Stack and persistence

- Java 21, Spring Boot 3.5.4, Maven wrapper, Spring MVC/Security, SpringDoc 2.8.10, Spring Boot Admin client.
- MongoDB **`notification-db`** in StudyMap's `memap-mongo` container: collections `notifications` and `notification_templates`.
- Redis Streams for event ingestion/recovery and Redis Pub/Sub for SSE fan-out. StudyMap publishes Redis on host port **6382**, mapping to container port **6379**.
- No PostgreSQL/MySQL, RabbitMQ, or gRPC integration is implemented in this service's current source/dependencies. The standalone Compose file's `GRPC_CLIENT_ROADMAP_ADDRESS` variable is unused.

### Three ingestion paths

| Path | Behavior |
| --- | --- |
| Authenticated REST send | Accepts caller-supplied title/content/receiver/channel, takes sender from the JWT subject, and saves to MongoDB. This path does **not** publish an SSE event. |
| Internal HTTP API | Checks `X-Internal-Api-Key`, renders a hardcoded event template from metadata, saves to MongoDB, and publishes a Redis Pub/Sub event. |
| Redis Stream | Reads publisher fields, validates the event type, renders a MongoDB template (or fallback content), saves to MongoDB, publishes a Pub/Sub event, and acknowledges the stream entry. |

The two event paths use different template sources: `NotificationContentBuilder` contains the internal API templates; `NotificationStreamConsumer` reads `notification_templates`. Editing MongoDB templates therefore affects stream rendering, not the internal API's hardcoded templates.

`Channel` has `SYSTEM` and `EMAIL` values, but the current service does not implement SMTP email delivery.

## API reference

Direct base URL: `http://localhost:8091/notification`. Gateway base URL: `http://localhost:8090/notification`. All paths below are relative to that base.

| Method | Path | Authentication / behavior |
| --- | --- | --- |
| POST | `/api/v1/notifications` | JWT; save a notification, HTTP 200 |
| GET | `/api/v1/notifications` | JWT; list current receiver's notifications |
| GET | `/api/v1/notifications/{id}` | JWT; get a notification owned by the current receiver |
| PATCH | `/api/v1/notifications/{id}/read` | JWT; mark owned notification read |
| PATCH | `/api/v1/notifications/{id}/unread` | JWT; mark owned notification unread |
| PATCH | `/api/v1/notifications/read-all` | JWT; mark all unread notifications for the current receiver read |
| GET | `/api/v1/notifications/stream` | JWT; SSE connection |
| POST | `/api/v1/notifications/internal` | `X-Internal-Api-Key`; save and publish an event, HTTP 201 |

Listing accepts `page` (default 0) and `size` (default 20), sorted by `createdAt` descending. Reads and read-state changes use the JWT subject as receiver; a missing notification or one belonging to another receiver returns `NOTIFICATION_NOT_FOUND` (6003 / HTTP 404).

REST send request:

```json
{
  "title": "Learning reminder",
  "content": "Continue your roadmap today",
  "receiver": "recipient-keycloak-user-id",
  "channel": "SYSTEM"
}
```

`title` and `receiver` must be nonblank. Normal API responses use `ApiResponse<T>` with success `code: 1000` and payload field **`result`**. Null fields are omitted. Mark-read responses contain a message without a result payload.

### Internal event request

Send directly to `http://localhost:8091/notification/api/v1/notifications/internal` with header `X-Internal-Api-Key` matching `INTERNAL_API_KEY`:

```json
{
  "eventType": "ROADMAP_SHARED",
  "receiverId": "recipient-keycloak-user-id",
  "senderId": "sender-keycloak-user-id",
  "metadata": {
    "senderName": "Teacher",
    "roadmapName": "Java Basics",
    "referenceType": "ROADMAP",
    "referenceId": "roadmap-id"
  }
}
```

Provide a metadata object (use `{}` when empty): `sendInternal` reads `referenceType` and `referenceId` from it. `eventType` and `receiverId` are validated as nonblank. The service exempts this exact internal path from JWT authentication and checks the API key in its filter; a missing/incorrect key returns 6001 / HTTP 403. StudyMap Gateway still requires JWT for this route, so service-to-service API-key-only callers should use the direct service URL.

Accepted event names come from [NotificationEventType.java](src/main/java/com/memap/notificationservice/model/NotificationEventType.java):

```text
ROADMAP_SHARED, ROADMAP_ADDED_AS_MEMBER, ROADMAP_ROLE_ASSIGNED,
ROADMAP_ACCESS_REMOVED, ROADMAP_COMPLETED, PROFILE_WELCOME,
PASSWORD_RESET_REQUESTED, PASSWORD_CHANGED,
AI_ROADMAP_GENERATED, AI_ROADMAP_GENERATION_FAILED
```

Sixteen MongoDB templates are seeded, but that list is different from the ten accepted enum values. A seeded template does not by itself make its event type accepted by the consumer. AI events have hardcoded internal templates but no corresponding seeded MongoDB templates; the stream consumer uses its fallback when those templates are missing.

### SSE delivery

Subscribe to `/api/v1/notifications/stream`. For browser `EventSource`, use Gateway with `?token=<access-token>`; for clients supporting headers, send `Authorization: Bearer <access-token>`.

```javascript
const stream = new EventSource(
  `http://localhost:8090/notification/api/v1/notifications/stream?token=${encodeURIComponent(accessToken)}`
);
stream.addEventListener("notification", (event) => {
  const notification = JSON.parse(event.data);
  console.log(notification);
});
// Close when leaving the page: stream.close();
```

`accessToken` must be the current Keycloak access token. SSE data is a `NotificationPushEvent` with `notificationId`, `receiverId`, `title`, `content`, `eventType`, `createdAt`, `referenceId`, and `referenceType`.

- Multiple connections per user are supported. Each instance subscribes to Redis channel `user_notif:{userId}` while it has local connections for that user.
- The server sends an initial `connected` comment and heartbeat comments every 30 seconds. Connection timeout defaults to 300,000 ms.
- Current SSE delivery is live Pub/Sub fan-out. There is no event replay or `Last-Event-ID` recovery implementation; fetch persisted notifications through REST after reconnecting.
- Read/unread changes save state without publishing a separate SSE update.

## Redis Stream contract and recovery

Publish entries to `STREAM_NAME` with these fields:

| Field | Meaning |
| --- | --- |
| `template_key` | An accepted `NotificationEventType` name |
| `receiver_user_id` | Recipient's Keycloak user ID |
| `origin_service` | Source service; stored as sender |
| `reference_type`, `reference_id` | Optional referenced resource |
| `metadata` | JSON object rendered into `{{placeholder}}` template values |

The stream/group initializer uses `XGROUP CREATE ... $ MKSTREAM`: a newly created group starts at the current end, rather than replaying the full pre-existing stream. Existing groups are retained. The consumer reads batches of up to 10 using a virtual thread; a persisted `streamMessageId` is checked before saving a repeated stream entry.

Invalid event types or blank receiver IDs are acknowledged and skipped. Processing exceptions leave entries pending. Every 60 seconds, the recovery worker checks up to 100 pending entries, claims those idle longer than `IDLE_THRESHOLD_MS`, and retries or moves them to the DLQ when the inspected delivery count is greater than `MAX_RETRIES`. This is not a fixed immediate retry loop.

DLQ entries retain original fields plus `failure_reason` and `original_id`; the source entry is acknowledged and the DLQ is approximately trimmed to `DLQ_MAX_LEN`.

MongoDB save, Pub/Sub publication, and stream acknowledgement are separate operations. The publisher catches/logs delivery errors, so an acknowledged/persisted notification does not guarantee live SSE delivery. The stream ID check provides deduplication logic, not a guarantee of exactly-once end-to-end delivery.

## Security and configuration

[application.yaml](src/main/resources/application.yaml) imports `optional:file:.env[.properties]` relative to the process working directory. Run Maven from this service directory when using its `.env`.

The service uses `TrustedGatewayJwtDecoder`, which parses JWT claims without independently validating signature, issuer, or expiry. External user requests rely on Gateway's Keycloak validation. Notification itself does **not** currently read `KEYCLOAK_ISSUER_URI` / `KEYCLOAK_JWK_SET_URI`.

| Variable | Default in application settings | Purpose |
| --- | --- | --- |
| `MONGODB_URI` | `mongodb://localhost:27017/notification-db?directConnection=true` | MongoDB connection |
| `REDIS_HOST` | `localhost` | Redis host |
| `REDIS_PORT` | `6382` | Host Redis port |
| `INTERNAL_API_KEY` | `changeme-local-dev-only` | Internal API shared key |
| `PROFILE_SERVICE_URL` | `http://profile-service:8082/profile` | Profile endpoint used to revalidate long-lived SSE sessions |
| `NOTIFICATION_SSE_ACCOUNT_STATUS_CHECK_MS` | `15000` | Interval for closing SSE sessions when a Redis revocation event was missed; status lookup fails closed |
| `STREAM_NAME` | `notification_stream` | Input stream |
| `GROUP_NAME` | `notification_group` | Consumer group |
| `CONSUMER_NAME` | `notification-service-1` | Consumer identity; distinguish instances when scaling |
| `MAX_RETRIES` | `3` | Recovery delivery-count threshold |
| `IDLE_THRESHOLD_MS` | `30000` | Minimum idle time for recovery |
| `DLQ_STREAM_NAME` | `notification_stream_dlq` | Dead-letter stream |
| `DLQ_MAX_LEN` | `1000` | Approximate DLQ retention length |
| `SSE_TIMEOUT_MS` | `300000` | SSE emitter timeout |
| `MONGODB_INITIALIZE_ON_STARTUP` | `true` | Create startup indexes and seed missing templates |
| `SPRING_BOOT_ADMIN_URL` | `http://localhost:8095` | Admin registration URL |
| `NOTIFICATION_SERVICE_URL` | `http://localhost:8091/notification` | Advertised service URL |
| `GATEWAY_URL` | `http://localhost:8090` | Advertised OpenAPI server base |

Match `STREAM_NAME` with publishers and `INTERNAL_API_KEY` with direct HTTP callers. Redis publishers do not authenticate using that HTTP API key.

## Running locally

### Through StudyMap Compose

From **StudyMap root**, with its environment files and infrastructure prepared:

```powershell
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build notification-service
docker compose -f docker-compose.yml -f docker-compose.dev.yml logs --tail 100 notification-service
```

The root configuration overrides MongoDB to `mongodb:27017/notification-db` and Redis to `redis:6379`, loading service settings from `notification-serice/.env`. See the [StudyMap setup guide](https://github.com/MinhPham204/studymap-platform#readme) for new-volume initialization and local Keycloak setup.

### Maven

Start MongoDB and Redis first. Use host addresses in `.env`: `MONGODB_URI=mongodb://localhost:27017/notification-db?directConnection=true`, `REDIS_HOST=localhost`, `REDIS_PORT=6382` for StudyMap's published ports. From **notification-serice**, with Java 21 installed:

```powershell
./mvnw.cmd spring-boot:run
```

On Unix, use `./mvnw spring-boot:run`. Gateway/Keycloak are needed for the full validated user flow; the internal API uses its shared key.

### Service-only Compose

[docker-compose.yml](docker-compose.yml) builds this service and joins external network `studymap_memap-network`. It does not provision MongoDB or Redis. Those containers and that network must already exist.

Unlike root Compose, this file interpolates `REDIS_HOST` / `REDIS_PORT` from `.env`. For container deployment, explicitly supply the Docker Redis address so host-oriented `.env` settings do not override it (PowerShell, from the service directory):

```powershell
$env:REDIS_HOST = 'redis'
$env:REDIS_PORT = '6379'
docker compose up -d --build
Remove-Item Env:REDIS_HOST, Env:REDIS_PORT
```

Choose either root-managed or service-only deployment for this service to avoid competing containers on port 8091. The Dockerfile builds with Maven/JDK 21 and skips tests.

## Database definition and initialization

[init-notification-db.js](src/main/resources/db/mongo/init-notification-db.js) is an executable MongoDB definition for `notification-db`: it creates the two collections, their explicit indexes, and 16 default templates. Existing templates are preserved via `$setOnInsert`; it does not insert sample user notifications or export live data.

With `mongosh` installed, from the service directory:

```powershell
mongosh 'mongodb://localhost:27017/?directConnection=true' --file src/main/resources/db/mongo/init-notification-db.js
```

Spring Boot does not execute this JavaScript file automatically. `MongoPersistenceInitializer` independently creates the receiver/createdAt index and unique `template_key` index, then seeds missing templates on startup unless disabled. The `streamMessageId` unique/sparse annotation is not one of those explicit startup indexes; inspect actual indexes rather than assuming all annotations have been applied. The old SQL migrations V6/V7 are no longer present.

## Health, API docs, and tests

- [Health](http://localhost:8091/notification/actuator/health)
- [Swagger UI](http://localhost:8091/notification/swagger-ui.html)
- [OpenAPI JSON](http://localhost:8091/notification/v3/api-docs)
- [Gateway Swagger](http://localhost:8090/swagger-ui.html)

Actuator and Swagger/OpenAPI paths are permitted without JWT. Swagger advertises `${GATEWAY_URL}/notification`; set `GATEWAY_URL=http://localhost:8091` when testing directly without Gateway.

From the service directory (Windows; use `./mvnw` on Unix):

```powershell
./mvnw.cmd test
./mvnw.cmd package -DskipTests
```

The current suite contains one Spring context smoke test, `NotificationServiceApplicationTests`. It disables MongoDB startup initialization but does not mock Redis or disable the stream initializer/consumer. Provide reachable infrastructure; Testcontainers dependencies in `pom.xml` do not mean this test provisions containers. There are no dedicated REST/SSE/retry behavior tests in the current suite.

See [ErrorCode.java](src/main/java/com/memap/notificationservice/exception/ErrorCode.java) for error mappings: 6001 for invalid internal key, 6002 for invalid event type, and 6003 for notification not found.

## StudyMap submodule updates

The [notification workflow](.github/workflows/notify-studymap.yml) runs on pushes to `main` or manually. With `STUDYMAP_DISPATCH_TOKEN`, it sends `notification-service-main-updated` to StudyMap; a missing token warns and skips sending.

StudyMap's updater resolves this repository's `main` and updates gitlink `notification-serice` on StudyMap's default branch. It also supports scheduled checks every 15 minutes and manual runs. Publish the sender on this repository's `main` and the updater/helper on StudyMap's default branch to activate them. [Notification main](https://github.com/MinhPham204/studymap-notification/tree/main) opens the branch directly; a submodule entry opens its recorded commit.
