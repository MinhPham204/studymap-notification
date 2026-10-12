package com.memap.notificationservice.model;

import java.time.Instant;
import java.util.UUID;

public class Notification {
  private String id;
  private String title;
  private String content;
  private String sender;
  private String receiver;
  private Channel channel;
  private boolean read;
  private Instant readAt;
  private Instant createdAt;
  private String referenceId;
  private String referenceType;
  private String streamMessageId;

  private Notification(String id, String title, String content, String sender,
      String receiver, Channel channel, boolean read, Instant readAt, Instant createdAt,
      String referenceId, String referenceType, String streamMessageId) {
    this.id = id;
    this.title = title;
    this.content = content;
    this.sender = sender;
    this.receiver = receiver;
    this.channel = channel;
    this.read = read;
    this.readAt = readAt;
    this.createdAt = createdAt;
    this.referenceId = referenceId;
    this.referenceType = referenceType;
    this.streamMessageId = streamMessageId;
  }

  public static Notification create(String title, String content, String sender,
      String receiver, Channel channel) {
    return new Notification(
        UUID.randomUUID().toString(),
        title, content, sender, receiver, channel,
        false, null, Instant.now(), null, null, null);
  }

  public static Notification create(String title, String content, String sender,
      String receiver, Channel channel, String referenceType, String referenceId,
      String streamMessageId) {
    return new Notification(
        UUID.randomUUID().toString(),
        title, content, sender, receiver, channel,
        false, null, Instant.now(), referenceId, referenceType, streamMessageId);
  }

  public static Notification reconstitute(String id, String title, String content, String sender,
      String receiver, Channel channel, boolean read, Instant readAt,
      Instant createdAt) {
    return new Notification(id, title, content, sender, receiver, channel, read, readAt, createdAt,
        null, null, null);
  }

  public static Notification reconstitute(String id, String title, String content, String sender,
      String receiver, Channel channel, boolean read, Instant readAt,
      Instant createdAt, String referenceId, String referenceType, String streamMessageId) {
    return new Notification(id, title, content, sender, receiver, channel, read, readAt, createdAt,
        referenceId, referenceType, streamMessageId);
  }

  public void markAsRead() {
    this.read = true;
    if (this.readAt == null) {
      this.readAt = Instant.now();
    }
  }

  public void markAsUnread() {
    this.read = false;
    this.readAt = null;
  }

  public String getId() {
    return id;
  }

  public String getTitle() {
    return title;
  }

  public String getContent() {
    return content;
  }

  public String getSender() {
    return sender;
  }

  public String getReceiver() {
    return receiver;
  }

  public Channel getChannel() {
    return channel;
  }

  public boolean isRead() {
    return read;
  }

  public Instant getReadAt() {
    return readAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public String getReferenceId() {
    return referenceId;
  }

  public String getReferenceType() {
    return referenceType;
  }

  public String getStreamMessageId() {
    return streamMessageId;
  }
}
