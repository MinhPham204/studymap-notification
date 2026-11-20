package com.memap.notificationservice.service.stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.memap.notificationservice.config.*;
import com.memap.notificationservice.config.security.*;
import com.memap.notificationservice.controller.NotificationController;
import com.memap.notificationservice.controller.SseNotificationController;
import com.memap.notificationservice.exception.GlobalExceptionHandler;
import com.memap.notificationservice.repository.NotificationMongoRepository;
import com.memap.notificationservice.service.*;
import com.memap.notificationservice.sse.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

/** Real sockets, stream consumer, Mongo repositories, Pub/Sub and SSE; no transport mocks. */
@SpringBootTest(classes = ClassAnnouncementLiveTransportTest.Application.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.servlet.context-path=", "spring.boot.admin.client.enabled=false",
                "notification.internal.api-key=live-test-only", "notification.sse.timeout-ms=60000"})
@EnabledIfEnvironmentVariable(named = "C2_LIVE_TRANSPORT_TEST", matches = "true")
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ClassAnnouncementLiveTransportTest {
    private static final String RUN = UUID.randomUUID().toString().replace("-", "");
    private static final String DATABASE = "c2_live_transport_" + RUN;
    private static final String STREAM = "c2_live_stream_" + RUN;
    private static final String GROUP = "c2_live_group_" + RUN;
    private static final String STUDENT = "c2-live-s1-" + RUN;
    private static final String OUTSIDER = "c2-live-s2-" + RUN;

    @Configuration
    @EnableAutoConfiguration
    @EnableMongoRepositories(basePackageClasses = NotificationMongoRepository.class)
    @Import({RedisConfig.class, MongoConfig.class, RedisStreamInitializer.class,
            SecurityConfig.class, CustomAuthoritiesConverter.class, JwtAuthenticationEntryPoint.class,
            InternalApiKeyFilter.class, JwtFromQueryParamFilter.class, GlobalExceptionHandler.class,
            NotificationController.class, SseNotificationController.class, SseConnectionManager.class,
            SseRedisSubscriber.class, NotificationStreamConsumer.class, NotificationPubSubPublisher.class,
            SendNotificationService.class, GetNotificationService.class, MarkAsReadService.class,
            NotificationContentBuilder.class})
    static class Application {
        // Test-only identity provider. Production SecurityFilterChain and controllers remain in use.
        @Bean @Primary JwtDecoder liveTestDecoder() {
            return token -> {
                if (!token.equals(STUDENT) && !token.equals(OUTSIDER)) throw new BadJwtException("Unknown test identity");
                return Jwt.withTokenValue(token).header("alg", "test-only").subject(token)
                        .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(120))
                        .claim("realm_access", Map.of("roles", List.of("STUDENT"))).build();
            };
        }
    }

    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> Objects.requireNonNull(System.getenv("C2_TEST_MONGO_URI")));
        registry.add("spring.data.mongodb.database", () -> DATABASE);
        registry.add("spring.data.redis.host", () -> Objects.requireNonNull(System.getenv("C2_TEST_REDIS_HOST")));
        registry.add("spring.data.redis.port", () -> System.getenv().getOrDefault("C2_TEST_REDIS_PORT", "6379"));
        registry.add("notification.stream.stream-name", () -> STREAM);
        registry.add("notification.stream.group-name", () -> GROUP);
        registry.add("notification.stream.consumer-name", () -> "test-consumer-" + RUN);
    }

    @LocalServerPort int port;
    @Autowired StringRedisTemplate redis;
    @Autowired MongoTemplate mongo;
    @Autowired NotificationMongoRepository repository;
    @Autowired ObjectMapper mapper;
    @Autowired NotificationStreamConsumer consumer;
    @Autowired RedisMessageListenerContainer listeners;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @BeforeAll void verifyIsolationBeforePublishing() {
        assertThat(mongo.getDb().getName()).isEqualTo(DATABASE);
    }

    @AfterAll void cleanup() {
        consumer.stop();
        listeners.stop();
        // Only this run's UUID-prefixed stream and database; never FLUSHDB or an application database.
        redis.delete(STREAM);
        assertThat(mongo.getDb().getName()).isEqualTo(DATABASE);
        mongo.getDb().drop();
        http.close();
    }

    private URI uri(String path) { return URI.create("http://localhost:" + port + "/api/v1/notifications" + path); }
    private HttpResponse<String> request(String path, String token) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(5)).GET();
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private final class SseSession implements AutoCloseable {
        final InputStream input;
        final BlockingQueue<JsonNode> events = new LinkedBlockingQueue<>();
        final Thread reader;
        SseSession(String user, boolean queryToken) throws Exception {
            var builder = HttpRequest.newBuilder(uri(queryToken ? "/stream?token=" + user + "&userId=" + OUTSIDER : "/stream"))
                    .timeout(Duration.ofSeconds(10)).header("Accept", "text/event-stream").GET();
            if (!queryToken) builder.header("Authorization", "Bearer " + user);
            var response = http.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("content-type").orElse("")).contains("text/event-stream");
            input = response.body();
            reader = Thread.ofVirtual().start(() -> {
                try (var lines = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = lines.readLine()) != null) {
                        if (line.startsWith("data:")) events.add(mapper.readTree(line.substring(5)));
                    }
                } catch (IOException closedConnection) {
                    // Session cleanup closes the live HTTP stream.
                }
            });
        }
        @Override public void close() throws Exception { input.close(); reader.interrupt(); reader.join(2000); }
    }

    private void publish(String eventId, String receiver) throws Exception {
        Map<String, String> payload = Map.of("template_key", "CLASS_ANNOUNCEMENT", "origin_service", "roadmap-service",
                "receiver_user_id", receiver, "reference_type", "CLASS", "reference_id", "class-" + RUN,
                "metadata", mapper.writeValueAsString(Map.of("eventId", eventId, "body", "Private content must not enter the inbox")));
        redis.opsForStream().add(StreamRecords.mapBacked(payload).withStreamKey(STREAM));
    }

    @Test @Order(1) void realStreamPersistsPushesToOnlyTheRecipientAndDeduplicatesRetries() throws Exception {
        String eventId = RUN + ":announcement:s1";
        try (var student = new SseSession(STUDENT, true); var outsider = new SseSession(OUTSIDER, false)) {
            publish(eventId, STUDENT);
            JsonNode event = student.events.poll(15, TimeUnit.SECONDS);
            assertThat(event).as("notification delivered over real HTTP SSE").isNotNull();
            assertThat(event.get("receiverId").asText()).isEqualTo(STUDENT);
            assertThat(event.get("eventType").asText()).isEqualTo("CLASS_ANNOUNCEMENT");
            assertThat(event.get("referenceType").asText()).isEqualTo("CLASS");
            assertThat(event.get("referenceId").asText()).isEqualTo("class-" + RUN);
            assertThat(event.toString()).doesNotContain("Private content", "eventId");
            String notificationId = event.get("notificationId").asText();
            assertThat(repository.findById(notificationId)).isPresent();
            assertThat(mapper.readTree(request("", STUDENT).body()).at("/result/content")).hasSize(1);
            assertThat(mapper.readTree(request("", OUTSIDER).body()).at("/result/content")).hasSize(0);
            assertThat(request("/" + notificationId, OUTSIDER).statusCode()).isEqualTo(404);
            assertThat(request("/" + notificationId, STUDENT).statusCode()).isEqualTo(200);
            assertThat(outsider.events.poll(500, TimeUnit.MILLISECONDS)).isNull();

            publish(eventId, STUDENT); // New Redis record ID, identical logical delivery.
            assertThat(student.events.poll(2, TimeUnit.SECONDS)).isNull();
            assertThat(repository.count()).isEqualTo(1);
            await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                    assertThat(redis.opsForStream().pending(STREAM, GROUP).getTotalPendingMessages()).isZero());
        }
    }

    @Test @Order(2) void realHttpRequiresAuthenticationAndIgnoresCallerSelectedInboxIdentity() throws Exception {
        assertThat(request("/stream", null).statusCode()).isEqualTo(401);
        assertThat(request("", null).statusCode()).isEqualTo(401);
        assertThat(request("", "not-a-test-user").statusCode()).isEqualTo(401);
        String id = RUN + ":http-auth";
        publish(id, STUDENT);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(repository.existsByStreamMessageId("class-announcement:" + id)).isTrue());
        var response = request("?receiver=" + STUDENT + "&userId=" + STUDENT, OUTSIDER);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(response.body()).at("/result/content")).hasSize(0);
    }
    @Test @Order(3) void revisionIdentitiesPersistSeparatelyWhileTransportRetriesRemainDeduplicated() throws Exception {
        long before = repository.count();
        String first = "v2:" + "a".repeat(64), edited = "v2:" + "b".repeat(64);
        publish(first, STUDENT);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(repository.count()).isEqualTo(before + 1));
        publish(first, STUDENT); publish(edited, STUDENT);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(repository.count()).isEqualTo(before + 2));
        assertThat(repository.findByStreamMessageId("class-announcement:" + first)).isPresent();
        assertThat(repository.findByStreamMessageId("class-announcement:" + edited)).isPresent();
    }
}
