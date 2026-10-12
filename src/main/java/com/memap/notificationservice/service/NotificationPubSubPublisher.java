package com.memap.notificationservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.memap.notificationservice.dto.NotificationPushEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationPubSubPublisher {

  private static final String CHANNEL_PREFIX = "user_notif:";

  private final StringRedisTemplate stringRedisTemplate;
  private final ObjectMapper objectMapper;

  public void publish(NotificationPushEvent event) {
    try {
      String channel = CHANNEL_PREFIX + event.receiverId();
      String payload = objectMapper.writeValueAsString(event);
      stringRedisTemplate.convertAndSend(channel, payload);
      log.info("Published notification {} to Redis channel {}, receiverId={}", event.notificationId(), channel, event.receiverId());
    } catch (JsonProcessingException e) {
      log.warn("Failed to serialize notification {} for Pub/Sub: {}", event.notificationId(), e.getMessage());
    } catch (Exception e) {
      log.warn("Failed to publish notification {} to Redis Pub/Sub: {}", event.notificationId(), e.getMessage());
    }
  }
}
