package com.memap.notificationservice.sse;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.memap.notificationservice.dto.NotificationPushEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SseRedisSubscriber implements MessageListener {

  private static final String CHANNEL_PREFIX = "user_notif:";

  private final SseConnectionManager sseConnectionManager;
  private final ObjectMapper objectMapper;

  @Override
  public void onMessage(Message message, byte[] pattern) {
    String channel = new String(message.getChannel());
    String userId = channel.substring(CHANNEL_PREFIX.length());
    String body = new String(message.getBody());
    log.info("Received Pub/Sub message on channel {}, userId={}", channel, userId);
    try {
      NotificationPushEvent event = objectMapper.readValue(body, NotificationPushEvent.class);
      log.info("Deserialized push event: notificationId={}, title={}", event.notificationId(), event.title());
      sseConnectionManager.send(userId, event);
    } catch (JsonProcessingException e) {
      log.warn("Failed to deserialize push event on channel {}: {}", channel, e.getMessage());
    }
  }
}
