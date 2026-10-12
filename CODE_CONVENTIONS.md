# Code Conventions — Notification Service (Spring Boot)

> Java 21 · Spring Boot 3.5.x · Clean Architecture (Hexagonal) · MySQL · Redis · Keycloak JWT

---

## 1. Architecture

### Clean Architecture (Ports & Adapters)

```
presentation/  →  application/  ↔  domain/
                      ↓
               infrastructure/
```

| Layer              | Responsibility                                         | Rules                                                   |
| ------------------ | ------------------------------------------------------ | ------------------------------------------------------- |
| **domain**         | Business logic, entities, enums                        | Pure Java — NO framework annotations, NO Lombok, NO JPA |
| **application**    | Use cases, DTOs, port interfaces                       | Depends only on `domain`. DTOs are Java `record`s       |
| **infrastructure** | JPA entities, persistence adapters, configs, messaging | Implements output ports. Uses Spring, JPA, Redis, etc.  |
| **presentation**   | REST controllers, web DTOs, web mappers                | Implements input adapters. Depends on application ports |

### Dependency Rule

Inner layers NEVER depend on outer layers. Domain knows nothing about Spring, JPA, or HTTP.

---

## 2. Package Structure

```
com.memap.notificationservice
├── application
│   ├── dto                     # Command/Response records (layer boundary)
│   ├── port
│   │   ├── input               # Use case interfaces (driven by presentation)
│   │   └── output              # Persistence/infra port interfaces (driven by services)
│   └── service                 # Use case implementations
├── constant                    # Enums (ErrorCode), static constants
├── domain
│   └── model                   # Pure domain entities and value objects
├── exception                   # AppException, GlobalExceptionHandler
├── infrastructure
│   ├── config                  # Spring configs (JPA, OpenAPI, Redis, WebSocket)
│   │   └── security            # SecurityConfig, JWT interceptors, auth converters
│   ├── messaging               # Redis Stream consumers, Pub/Sub subscribers
│   └── persistence
│       ├── adapter             # Output port implementations (*PersistenceAdapter)
│       ├── entity              # JPA entities (*Entity extends BaseModel)
│       ├── mapper              # Entity ↔ Domain manual mappers
│       └── repository          # Spring Data JPA repositories
├── presentation
│   ├── controller              # REST controllers
│   ├── dto                     # Request/Response DTOs, ApiResponse<T>
│   └── mapper                  # Web DTO ↔ Application DTO mappers
└── NotificationServiceApplication.java
```

---

## 3. Naming Conventions

### Classes

| Type                    | Pattern                            | Example                                                       |
| ----------------------- | ---------------------------------- | ------------------------------------------------------------- |
| Domain model            | Plain noun                         | `Notification`, `NotificationTemplate`                        |
| JPA entity              | `*Entity`                          | `NotificationEntity`, `NotificationTemplateEntity`            |
| Repository              | `*JpaRepository` or `*Repository`  | `NotificationJpaRepository`, `NotificationTemplateRepository` |
| Use case (input port)   | Action + `UseCase`                 | `SendNotificationUseCase`, `GetNotificationUseCase`           |
| Output port             | Business + `Port`                  | `NotificationPersistencePort`, `TemplateResolutionPort`       |
| Service (use case impl) | Action + `Service`                 | `SendNotificationService`, `ResolveTemplateService`           |
| Persistence adapter     | Business + `Adapter`               | `NotificationPersistenceAdapter`, `TemplateResolutionAdapter` |
| Controller              | Entity + `Controller`              | `NotificationController`                                      |
| Mapper                  | Context + `Mapper`                 | `NotificationPersistenceMapper`, `NotificationWebMapper`      |
| DTO (application)       | Action + `Command` / `Response`    | `SendNotificationCommand`, `NotificationResponse`             |
| DTO (presentation)      | Action + `Request` / `ResponseDto` | `SendNotificationRequest`, `NotificationResponseDto`          |
| Config                  | Feature + `Config`                 | `SecurityConfig`, `WebSocketConfig`, `RedisConfig`            |
| Exception               | Specific + `Exception`             | `AppException`                                                |

### Methods, Variables, Constants

| Item             | Convention       | Example                                          |
| ---------------- | ---------------- | ------------------------------------------------ |
| Methods          | camelCase        | `getByReceiver()`, `markAsRead()`, `toCommand()` |
| Fields/variables | camelCase        | `userId`, `notificationType`, `streamMessageId`  |
| Constants        | UPPER_SNAKE_CASE | `PUBLIC_ENDPOINTS`, `BEARER_AUTH`                |
| Enum values      | UPPER_SNAKE_CASE | `SYSTEM`, `EMAIL`, `CREATED`, `UNREAD`           |

### Database

| Item             | Convention                 | Example                                         |
| ---------------- | -------------------------- | ----------------------------------------------- |
| Table names      | `tbl_` prefix + snake_case | `tbl_notification`, `tbl_notification_template` |
| Column names     | snake_case                 | `user_id`, `notification_type`, `created_at`    |
| Index names      | `idx_` prefix              | `idx_notifications_stream_msg_id`               |
| Constraint names | `uk_` / `fk_` prefix       | `uk_template_key`                               |

### REST API

| Item            | Convention                       | Example                           |
| --------------- | -------------------------------- | --------------------------------- |
| URL paths       | Versioned, lowercase, kebab-case | `/api/v1/notifications`           |
| URL path params | `{camelCase}`                    | `/api/v1/notifications/{id}/read` |

---

## 4. Domain Model Rules

- **Pure Java classes** — no Lombok, no Spring/JPA annotations.
- **Immutable** — only getters, no setters. State changes via explicit methods.
- Use **factory methods** for creation and reconstitution:

```java
public class Notification {
    private String id;
    private String title;
    // ... (all fields with getters only)

    // Factory: new aggregate creation
    public static Notification create(String title, String content, ...) {
        Notification n = new Notification();
        n.id = UUID.randomUUID().toString();
        n.title = title;
        // ...
        return n;
    }

    // Factory: reconstitute from persistence
    public static Notification reconstitute(String id, String title, ...) {
        Notification n = new Notification();
        n.id = id;
        n.title = title;
        // ...
        return n;
    }

    // Behavior
    public void markAsRead() {
        this.readStatus = ReadStatus.READ;
        this.readAt = Instant.now();
    }
}
```

---

## 5. Application Layer Rules

### DTOs — Java Records

All application-layer DTOs are immutable `record`s:

```java
public record SendNotificationCommand(
        String title,
        String content,
        String sender,
        String receiver,
        Channel channel
) { }

public record NotificationResponse(
        String id,
        String title,
        String content,
        // ...
        Instant createdAt
) { }
```

### Use Case Ports (Input)

```java
public interface SendNotificationUseCase {
    NotificationResponse send(SendNotificationCommand command);
}
```

### Persistence Ports (Output)

```java
public interface NotificationPersistencePort {
    Notification save(Notification notification);
    Optional<Notification> findById(String id);
    Page<Notification> findByReceiver(String receiver, Pageable pageable);
}
```

### Service Implementation

```java
@Service
@RequiredArgsConstructor
public class SendNotificationService implements SendNotificationUseCase {

    private final NotificationPersistencePort persistencePort;

    @Override
    @Transactional
    public NotificationResponse send(SendNotificationCommand command) {
        Notification notification = Notification.create(
                command.title(), command.content(), command.sender(),
                command.receiver(), command.channel()
        );
        Notification saved = persistencePort.save(notification);
        return toResponse(saved);
    }
}
```

- Use `@Transactional` for writes, `@Transactional(readOnly = true)` for reads.
- Inject dependencies via **constructor injection** (`@RequiredArgsConstructor` + `final` fields).

---

## 6. Infrastructure Layer Rules

### JPA Entities

```java
@Entity
@Table(name = "tbl_notification")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class NotificationEntity extends BaseModel {
    @Id
    String id;

    @Column(name = "title")
    String title;

    @Column(name = "content", columnDefinition = "TEXT")
    String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type")
    String notificationType;

    // ...
}
```

### BaseModel (Audit Fields)

```java
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
@Getter @Setter
public class BaseModel {
    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;
}
```

- All entities extend `BaseModel`.
- Auditing enabled via `@EnableJpaAuditing` in `JpaConfig`.

### Mappers (Manual Static Methods)

```java
public class NotificationPersistenceMapper {
    private NotificationPersistenceMapper() {} // utility class — no instantiation

    public static NotificationEntity toEntity(Notification notification) {
        return NotificationEntity.builder()
                .id(notification.getId())
                .title(notification.getTitle())
                // ... field-by-field
                .build();
    }

    public static Notification toDomain(NotificationEntity entity) {
        return Notification.reconstitute(
                entity.getId(),
                entity.getTitle(),
                // ... arguments
        );
    }
}
```

- **All mapper methods are `static`.**
- **Private constructor** to prevent instantiation (utility class pattern).
- Persistence mappers bridge Entity ↔ Domain.
- Web mappers bridge Request/ResponseDto ↔ Command/Response.

### Persistence Adapter

```java
@Component
@RequiredArgsConstructor
public class NotificationPersistenceAdapter implements NotificationPersistencePort {

    private final NotificationJpaRepository repository;

    @Override
    public Notification save(Notification notification) {
        NotificationEntity entity = NotificationPersistenceMapper.toEntity(notification);
        NotificationEntity saved = repository.save(entity);
        return NotificationPersistenceMapper.toDomain(saved);
    }
}
```

---

## 7. Presentation Layer Rules

### Controllers

```java
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notification", description = "Notification management APIs")
public class NotificationController {

    private final SendNotificationUseCase sendNotificationUseCase;
    private final GetNotificationUseCase getNotificationUseCase;

    @PostMapping
    public ApiResponse<NotificationResponseDto> send(
            @RequestBody @Valid SendNotificationRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        String userId = jwt.getSubject();
        SendNotificationCommand command = NotificationWebMapper.toCommand(request, userId);
        NotificationResponse response = sendNotificationUseCase.send(command);
        NotificationResponseDto dto = NotificationWebMapper.toDto(response);
        return ApiResponse.<NotificationResponseDto>builder().result(dto).build();
    }

    @GetMapping
    public ApiResponse<Page<NotificationResponseDto>> getByReceiver(
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal Jwt jwt) {
        // ...
    }
}
```

- Controllers depend ONLY on input port interfaces (use cases), never on services directly.
- User identity extracted from `@AuthenticationPrincipal Jwt jwt` → `jwt.getSubject()`.

### Presentation DTOs

```java
public record SendNotificationRequest(
        @NotBlank(message = "Title is required")
        String title,
        String content,
        @NotBlank(message = "Receiver is required")
        String receiver,
        Channel channel
) { }
```

- Use Jakarta Bean Validation annotations (`@NotBlank`, `@NotNull`, etc.).
- Trigger validation with `@Valid` on controller parameters.

---

## 8. API Response Envelope

### Standard Wrapper

```java
@Data @Builder @NoArgsConstructor @AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {
    @Builder.Default
    int code = 1000;       // 1000 = success

    private String message;
    private T result;
}
```

### Response Examples

```json
// Success
{ "code": 1000, "result": { ... } }

// Success with message
{ "code": 1000, "message": "Notification marked as read" }

// Error
{ "code": 4001, "message": "Notification not found" }
```

- **Success code**: `1000` (default).
- **Null fields** are excluded from JSON (`@JsonInclude(NON_NULL)`).

---

## 9. Error Handling

### ErrorCode Enum

```java
@Getter
public enum ErrorCode {
    UNCATEGORIZED_EXCEPTION(9999, "Uncategorized error",      HttpStatus.INTERNAL_SERVER_ERROR),
    UNAUTHENTICATED       (3001, "Unauthenticated",           HttpStatus.UNAUTHORIZED),
    ACCESS_DENIED         (3002, "You do not have access",    HttpStatus.FORBIDDEN),
    METHOD_ARGUMENT_NOT_VALID(3003, "Argument not valid",     HttpStatus.BAD_REQUEST),
    INVALID_REQUEST       (3004, "Invalid request",           HttpStatus.BAD_REQUEST),
    METHOD_NOT_ALLOWED    (3005, "Method not allowed",        HttpStatus.METHOD_NOT_ALLOWED),
    NOTIFICATION_NOT_FOUND(4001, "Notification not found",    HttpStatus.NOT_FOUND),
    ;

    private final int code;
    private final String message;
    private final HttpStatusCode statusCode;

    ErrorCode(int code, String message, HttpStatusCode statusCode) { ... }
}
```

**Code Ranges:**

- `9999` — Uncategorized / unexpected
- `3xxx` — General errors (auth, validation, HTTP method)
- `4xxx` — Notification-specific business errors

### AppException

```java
public class AppException extends RuntimeException {
    private final ErrorCode errorCode;

    public AppException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }
}
```

### GlobalExceptionHandler

```java
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(AppException.class)
    ResponseEntity<ApiResponse<Void>> handlingAppException(AppException exception) {
        ErrorCode errorCode = exception.getErrorCode();
        return ResponseEntity
                .status(errorCode.getStatusCode())
                .body(ApiResponse.<Void>builder()
                        .code(errorCode.getCode())
                        .message(errorCode.getMessage())
                        .build());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleValidationException(...) { ... }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handlingRuntimeException(Exception e) { ... }
}
```

---

## 10. Lombok Usage

| Annotation                                    | Where Used                                       |
| --------------------------------------------- | ------------------------------------------------ |
| `@Getter @Setter`                             | JPA entities, BaseModel                          |
| `@Builder`                                    | JPA entities                                     |
| `@NoArgsConstructor @AllArgsConstructor`      | JPA entities, ApiResponse                        |
| `@FieldDefaults(level = AccessLevel.PRIVATE)` | JPA entities, ApiResponse, services              |
| `@RequiredArgsConstructor`                    | Services, adapters, controllers (constructor DI) |
| `@Data`                                       | Only on `ApiResponse`                            |
| `@Slf4j`                                      | Services, exception handlers, consumers          |

> **Domain models** must NOT use Lombok.

---

## 11. Dependency Injection

- **Always use constructor injection** via `@RequiredArgsConstructor` + `final` fields.
- **Never** use `@Autowired` on fields.

```java
@Service
@RequiredArgsConstructor
public class SendNotificationService implements SendNotificationUseCase {
    private final NotificationPersistencePort persistencePort; // auto-injected
}
```

---

## 12. Security

- **OAuth2 Resource Server** with Keycloak JWT validation.
- `SecurityConfig` uses `NimbusJwtDecoder` with JWKS URI.
- User ID extracted from `jwt.getSubject()`.
- Roles extracted from Keycloak's `realm_access.roles` claim via `CustomAuthoritiesConverter`.
- Public endpoints whitelisted: Swagger, Actuator, WebSocket handshake.
- Secrets/credentials from **environment variables** only — never hardcoded.

---

## 13. Database & Migrations

- **Flyway** manages all schema changes → `src/main/resources/db/migration/`.
- Naming: `V{version}__{description}.sql` (e.g., `V3__create_notification_templates_table.sql`).
- `ddl-auto: none` — Hibernate does NOT manage schema.
- Use `Instant` for all timestamps (not `LocalDateTime`).

---

## 14. Testing Conventions

### Unit Tests

```java
@ExtendWith(MockitoExtension.class)
class ResolveTemplateServiceTest {

    @Mock
    private TemplateResolutionPort templateResolutionPort;

    @InjectMocks
    private ResolveTemplateService resolveTemplateService;

    @BeforeEach
    void setUp() { /* test data */ }

    @Test
    void shouldResolveAllPlaceholders() {
        // Arrange
        when(templateResolutionPort.findByTemplateKey("KEY"))
                .thenReturn(Optional.of(template));

        // Act
        ResolvedTemplate result = resolveTemplateService.resolve("KEY", metadata);

        // Assert
        assertThat(result.title()).isEqualTo("Expected Title");
    }
}
```

### Tools & Libraries

| Tool                 | Purpose                                                  |
| -------------------- | -------------------------------------------------------- |
| **JUnit 5**          | Test framework (`@ExtendWith`, `@Test`, `@BeforeEach`)   |
| **Mockito**          | Mocking (`@Mock`, `@InjectMocks`, `when().thenReturn()`) |
| **AssertJ**          | Fluent assertions (`assertThat(...).isEqualTo(...)`)     |
| **Spring Boot Test** | Integration tests (`@SpringBootTest`, `@WebMvcTest`)     |

### Test Method Naming

Use descriptive names: `shouldDoSomething_whenCondition` or `methodName_expectedBehavior`.

### Test Structure (AAA)

1. **Arrange** — set up test data and mocks
2. **Act** — call the method under test
3. **Assert** — verify the result

---

## 15. Configuration

### application.yaml Patterns

```yaml
spring:
  application:
    name: notification-service
  datasource:
    url: jdbc:mysql://${MYSQL_HOST:localhost}:${MYSQL_PORT:3306}/notification_service
    username: ${MYSQL_USERNAME:notification_service}
    password: ${MYSQL_PASSWORD:notification_service}
  jpa:
    hibernate:
      ddl-auto: none
  data:
    redis:
      host: ${REDIS_HOST:localhost}
      port: ${REDIS_PORT:6379}
  flyway:
    enabled: true
    baseline-on-migrate: true

server:
  port: 8091
  servlet:
    context-path: /notification
```

- All external config via **environment variables** with sensible localhost defaults.
- Context path set per service.

---

## 16. Pagination

- Default page size: **20**.
- Use `@PageableDefault(size = 20) Pageable pageable` in controllers.
- Pass `Pageable` through ports to repository layer.

---

## 17. Logging

- Use **SLF4J** via Lombok `@Slf4j`.
- Log at appropriate levels:
  - `log.error(...)` — failures, exceptions
  - `log.warn(...)` — recoverable issues
  - `log.info(...)` — business events (notification sent, consumed, etc.)
  - `log.debug(...)` — detailed flow for troubleshooting

---

## 18. Quick Reference Checklist

When adding a new feature:

- [ ] Domain model in `domain/model/` — pure Java, no annotations
- [ ] Application DTO (`record`) in `application/dto/`
- [ ] Input port in `application/port/input/` — use case interface
- [ ] Output port in `application/port/output/` — persistence interface
- [ ] Service in `application/service/` — implements input port, `@Transactional`
- [ ] JPA entity in `infrastructure/persistence/entity/` — extends `BaseModel`
- [ ] Repository in `infrastructure/persistence/repository/`
- [ ] Persistence mapper in `infrastructure/persistence/mapper/` — static methods
- [ ] Persistence adapter in `infrastructure/persistence/adapter/` — implements output port
- [ ] Controller in `presentation/controller/` — depends only on input ports
- [ ] Web DTOs in `presentation/dto/` — `record` with validation
- [ ] Web mapper in `presentation/mapper/` — static methods
- [ ] Flyway migration in `resources/db/migration/`
- [ ] Unit tests with Mockito + AssertJ
- [ ] Error codes added to `ErrorCode` enum if needed
