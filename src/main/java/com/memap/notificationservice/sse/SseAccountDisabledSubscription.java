package com.memap.notificationservice.sse;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SseAccountDisabledSubscription {
  private final SseRedisSubscriber subscriber;
  private final RedisMessageListenerContainer listenerContainer;

  @PostConstruct
  void subscribe() {
    listenerContainer.addMessageListener(subscriber, new ChannelTopic("user-account-disabled"));
  }
}
