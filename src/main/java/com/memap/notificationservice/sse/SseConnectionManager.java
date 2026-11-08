package com.memap.notificationservice.sse;

import com.memap.notificationservice.dto.NotificationPushEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Component
public class SseConnectionManager {

  private final Map<String, Map<String, SseEmitter>> emittersByUser = new ConcurrentHashMap<>();
  private final AtomicInteger totalConnectionCount = new AtomicInteger();

  public boolean register(String userId, String emitterId, SseEmitter emitter) {
    Map<String, SseEmitter> userEmitters = emittersByUser.computeIfAbsent(userId, ignored -> new ConcurrentHashMap<>());
    SseEmitter previous = userEmitters.put(emitterId, emitter);
    if (previous == null) {
      totalConnectionCount.incrementAndGet();
    }
    int userConnectionCount = userEmitters.size();

    log.info("SSE emitter registered for user {} with emitter {} (user connections: {}, total active: {})",
        userId, emitterId, userConnectionCount, totalConnectionCount.get());

    return previous == null && userConnectionCount == 1;
  }

  public boolean remove(String userId, String emitterId) {
    Map<String, SseEmitter> userEmitters = emittersByUser.get(userId);
    if (userEmitters == null) {
      return false;
    }

    SseEmitter removed = userEmitters.remove(emitterId);
    if (removed == null) {
      return false;
    }
    totalConnectionCount.decrementAndGet();

    boolean noConnectionsLeft = userEmitters.isEmpty();
    if (noConnectionsLeft) {
      emittersByUser.remove(userId, userEmitters);
    }

    log.info("SSE emitter removed for user {} with emitter {} (remaining user connections: {}, total active: {})",
        userId, emitterId, userEmitters.size(), totalConnectionCount.get());

    return noConnectionsLeft;
  }

  public void send(String userId, NotificationPushEvent event) {
    Map<String, SseEmitter> userEmitters = emittersByUser.get(userId);
    if (userEmitters == null || userEmitters.isEmpty()) {
      log.warn("No active SSE emitters for user {}, skipping push.", userId);
      return;
    }

    for (Map.Entry<String, SseEmitter> entry : userEmitters.entrySet()) {
      String emitterId = entry.getKey();
      SseEmitter emitter = entry.getValue();
      try {
        emitter.send(SseEmitter.event().name("notification").data(event));
        log.debug("SSE event sent to user {} on emitter {}: {}", userId, emitterId, event.notificationId());
      } catch (IOException e) {
        log.warn("Failed to send SSE event to user {} on emitter {}: {}", userId, emitterId, e.getMessage());
        remove(userId, emitterId);
      }
    }
  }

  public void closeAll(String userId) {
    Map<String, SseEmitter> userEmitters = emittersByUser.remove(userId);
    if (userEmitters == null || userEmitters.isEmpty()) return;
    userEmitters.forEach((emitterId, emitter) -> {
      totalConnectionCount.decrementAndGet();
      try {
        emitter.complete();
      } catch (RuntimeException exception) {
        log.debug("Could not gracefully close SSE emitter {} for disabled user {}", emitterId, userId);
        emitter.completeWithError(exception);
      }
    });
    log.info("Closed {} SSE connection(s) for disabled user {}", userEmitters.size(), userId);
  }

  public Set<String> activeUserIds() {
    return Set.copyOf(emittersByUser.keySet());
  }

  @Scheduled(fixedDelay = 30000)
  public void sendHeartbeat() {
    if (emittersByUser.isEmpty()) {
      return;
    }

    emittersByUser.forEach((userId, userEmitters) -> {
      userEmitters.forEach((emitterId, emitter) -> {
        try {
          emitter.send(SseEmitter.event().comment("heartbeat"));
        } catch (IOException e) {
          log.debug("Heartbeat failed for user {} on emitter {}, removing emitter", userId, emitterId);
          remove(userId, emitterId);
        }
      });
    });
  }

}
