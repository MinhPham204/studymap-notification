package com.memap.notificationservice.controller;

import com.memap.notificationservice.sse.SseConnectionManager;
import com.memap.notificationservice.sse.SseRedisSubscriber;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class SseNotificationController {

  private final SseConnectionManager sseConnectionManager;
  private final SseRedisSubscriber sseRedisSubscriber;
  private final RedisMessageListenerContainer redisMessageListenerContainer;

  @Value("${notification.sse.timeout-ms:300000}")
  private long sseTimeoutMs;

  @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter stream(@AuthenticationPrincipal Jwt jwt) {
    String userId = jwt.getSubject();
    String emitterId = UUID.randomUUID().toString();
    SseEmitter emitter = new SseEmitter(sseTimeoutMs);
    ChannelTopic topic = new ChannelTopic("user_notif:" + userId);

    boolean firstConnectionForUser = sseConnectionManager.register(userId, emitterId, emitter);
    if (firstConnectionForUser) {
      redisMessageListenerContainer.addMessageListener(sseRedisSubscriber, topic);
      log.info("Subscribed Redis listener for user {} on topic {}", userId, topic.getTopic());
    }

    Runnable cleanup = () -> {
      boolean lastConnectionRemoved = sseConnectionManager.remove(userId, emitterId);
      if (lastConnectionRemoved) {
        redisMessageListenerContainer.removeMessageListener(sseRedisSubscriber, topic);
        log.info("Unsubscribed Redis listener for user {} on topic {}", userId, topic.getTopic());
      }
      log.info("SSE connection cleaned up for user {} with emitter {}", userId, emitterId);
    };

    emitter.onCompletion(cleanup);
    emitter.onTimeout(cleanup);
    emitter.onError(ex -> cleanup.run());

    try {
      emitter.send(SseEmitter.event().comment("connected"));
    } catch (IOException ex) {
      cleanup.run();
    }

    log.info("SSE connection established for user {} with emitter {} (JWT sub: {})", userId, emitterId, jwt.getSubject());
    return emitter;
  }
}
