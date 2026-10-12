package com.memap.notificationservice.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Slf4j
@Component
@RequiredArgsConstructor
public class RedisStreamInitializer implements ApplicationRunner {

  private final StringRedisTemplate stringRedisTemplate;
  private final NotificationStreamProperties streamProperties;

  @Override
  public void run(ApplicationArguments args) {
    String streamName = streamProperties.getStreamName();
    String groupName = streamProperties.getGroupName();

    try {
      stringRedisTemplate.execute((RedisConnection connection) -> {
        byte[] create = "CREATE".getBytes(StandardCharsets.UTF_8);
        byte[] stream = streamName.getBytes(StandardCharsets.UTF_8);
        byte[] group = groupName.getBytes(StandardCharsets.UTF_8);
        byte[] start = "$".getBytes(StandardCharsets.UTF_8);
        byte[] mkstream = "MKSTREAM".getBytes(StandardCharsets.UTF_8);
        connection.execute("XGROUP", create, stream, group, start, mkstream);
        return null;
      });
      log.info("Created Redis stream group '{}' on stream '{}'", groupName, streamName);
    } catch (RuntimeException ex) {
      if (isBusyGroupError(ex)) {
        log.debug("Redis stream group '{}' already exists on stream '{}'", groupName, streamName);
        return;
      }
      throw ex;
    }
  }

  private boolean isBusyGroupError(Throwable t) {
    while (t != null) {
      if (t.getMessage() != null && t.getMessage().contains("BUSYGROUP")) {
        return true;
      }
      t = t.getCause();
    }
    return false;
  }
}
