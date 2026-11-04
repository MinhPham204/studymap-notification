package com.memap.notificationservice.repository;

import com.memap.notificationservice.repository.document.NotificationDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationMongoRepository extends MongoRepository<NotificationDocument, String> {
  Page<NotificationDocument> findByReceiver(String receiver, Pageable pageable);

  List<NotificationDocument> findByReceiverAndReadFalse(String receiver);

  boolean existsByStreamMessageId(String streamMessageId);
  Optional<NotificationDocument> findByStreamMessageId(String streamMessageId);
}
