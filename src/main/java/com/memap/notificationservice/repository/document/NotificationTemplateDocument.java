package com.memap.notificationservice.repository.document;

import com.memap.notificationservice.model.Channel;
import com.memap.notificationservice.model.NotificationType;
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
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;

@Document(collection = "notification_templates")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class NotificationTemplateDocument extends MongoAuditableDocument {
  @Id
  String id;
  @Indexed(unique = true)
  @Field("template_key")
  String templateKey;
  String title;
  String content;
  Channel channel;
  NotificationType notificationType;
  boolean deleted;
  Instant deletedAt;
  String deletedBy;
}
