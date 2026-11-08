package com.memap.notificationservice.sse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/** Revalidates long-lived SSE sessions so a lost Redis Pub/Sub event cannot preserve access. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SseAccountStatusReconciler {
  private final SseConnectionManager connectionManager;
  private final RestClient.Builder restClientBuilder;

  @Value("${notification.account-status.profile-service-url:${PROFILE_SERVICE_URL:http://profile-service:8082/profile}}")
  private String profileServiceUrl;

  @Value("${notification.internal.api-key:}")
  private String internalApiKey;

  @Scheduled(fixedDelayString = "${notification.sse.account-status-check-ms:15000}")
  public void reconcile() {
    if (connectionManager.activeUserIds().isEmpty()) return;
    RestClient client = restClientBuilder.baseUrl(profileServiceUrl).build();
    for (String userId : connectionManager.activeUserIds()) {
      try {
        Map<?, ?> response = client.get()
            .uri("/internal/users/{userId}/status", userId)
            .header("X-Internal-Api-Key", internalApiKey)
            .retrieve()
            .body(Map.class);
        if (response == null || !"ACTIVE".equals(response.get("result"))) {
          connectionManager.closeAll(userId);
        }
      } catch (RuntimeException exception) {
        log.warn("Could not verify account status for SSE user {}; closing sessions", userId);
        connectionManager.closeAll(userId);
      }
    }
  }
}
