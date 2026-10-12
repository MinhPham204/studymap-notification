package com.memap.notificationservice.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "notification.stream")
public class NotificationStreamProperties {

  private String streamName = "notification_stream";
  private String groupName = "notification_group";
  private String consumerName = "notification-service-1";
  private int maxRetries = 3;
  private long idleThresholdMs = 30000;
  private String dlqStreamName = "notification_stream_dlq";
  private long dlqMaxLen = 1000;
}
