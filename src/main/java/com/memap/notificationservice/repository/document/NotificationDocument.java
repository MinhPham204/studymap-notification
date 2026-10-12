package com.memap.notificationservice.repository.document;

import com.memap.notificationservice.model.Channel;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class NotificationDocument extends MongoAuditableDocument {
  @Id
  String id;
  String title;
  String content;
  String sender;
  @Indexed
  String receiver;
  Channel channel;
  boolean read;
  Instant readAt;
  String referenceId;
  String referenceType;
  @Indexed(unique = true, sparse = true)
  String streamMessageId;
}
