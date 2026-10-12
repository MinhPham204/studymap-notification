package com.memap.notificationservice.repository;

import com.memap.notificationservice.repository.document.NotificationTemplateDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface NotificationTemplateMongoRepository extends MongoRepository<NotificationTemplateDocument, String> {
  Optional<NotificationTemplateDocument> findByTemplateKey(String templateKey);
}
