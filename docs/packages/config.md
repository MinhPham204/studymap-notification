# Configuration and Security

Packages: `config`, `config.security`

## Config Components

### MongoConfig

- Enables Mongo auditing via `@EnableMongoAuditing`

### RedisConfig

- Provides:
  - `ObjectMapper` with Java time module and ISO time serialization
  - `StringRedisTemplate`
  - `RedisMessageListenerContainer`
- Annotated with `@EnableScheduling` (activates `StreamRecoveryWorker`)
- Annotated with `@EnableConfigurationProperties(NotificationStreamProperties.class)`

### NotificationStreamProperties

`@ConfigurationProperties(prefix = "notification.stream")` — binds stream configuration:

| Field             | Default                   | Purpose                           |
| ----------------- | ------------------------- | --------------------------------- |
| `streamName`      | `notification_stream`     | Redis Stream key to consume       |
| `groupName`       | `notification_group`      | Consumer group name               |
| `consumerName`    | `notification-service-1`  | Consumer identity (per instance)  |
| `maxRetries`      | `3`                       | DLQ threshold for recovery worker |
| `idleThresholdMs` | `60000`                   | Min idle time before XCLAIM       |
| `dlqStreamName`   | `notification_stream_dlq` | Dead-letter queue stream key      |
| `dlqMaxLen`       | `1000`                    | Max length cap for DLQ stream     |

### RedisStreamInitializer

`ApplicationRunner` that issues `XGROUP CREATE <streamName> <groupName> $ MKSTREAM` at startup.
Silently ignores `BUSYGROUP` errors (group already exists) by walking the full exception cause
chain to detect the wrapped `RedisBusyException`.

### OpenApiConfig

- Configures OpenAPI metadata and bearer JWT security scheme
- Uses gateway URL (`GATEWAY_URL`) for server entry

## Security Flow (ASCII)

```text
Incoming request
      |
      v
+------------------------+
| SecurityFilterChain    |
+------------------------+
   | public path? yes --> allow
   | internal path? --> InternalApiKeyFilter checks X-Internal-Api-Key
   | otherwise --> OAuth2 JWT auth via JwtDecoder
      |
      v
Controller
```

## SecurityConfig

- Stateless session policy
- CORS enabled
- CSRF disabled
- Public endpoints include:
  - `/actuator/**`
  - `/v3/api-docs/**`, `/api-docs/**`
  - `/swagger-ui/**`
  - `/ws/**`
  - `/api/v1/notifications/internal` (then guarded by API key filter)
- All other paths require authentication

## Security Helpers

### InternalApiKeyFilter

- Checks `X-Internal-Api-Key` for `/api/v1/notifications/internal`
- Reads expected key from `notification.internal.api-key`
- Returns 403 + code 6001 if invalid/missing

### JwtAuthenticationEntryPoint

- Produces standardized unauthenticated error response
- Uses `UNAUTHENTICATED` error code

### CustomAuthoritiesConverter

- Reads JWT claim `realm_access.roles`
- Converts roles to uppercase `GrantedAuthority`

### TrustedGatewayJwtDecoder

- Parses JWT token payload/headers
- Converts `Date` claims to `Instant`
- Used as custom `JwtDecoder` bean
