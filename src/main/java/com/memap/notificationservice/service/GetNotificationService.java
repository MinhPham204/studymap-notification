package com.memap.notificationservice.service;

import com.memap.notificationservice.dto.NotificationResponse;
import com.memap.notificationservice.exception.ErrorCode;
import com.memap.notificationservice.exception.AppException;
import com.memap.notificationservice.repository.NotificationMongoRepository;
import com.memap.notificationservice.repository.mapper.NotificationPersistenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetNotificationService {

  private final NotificationMongoRepository mongoRepository;

  public NotificationResponse getById(String id, String userId) {
    var notification = mongoRepository.findById(id)
        .map(NotificationPersistenceMapper::toDomain)
        .filter(n -> n.getReceiver().equals(userId))
        .orElseThrow(() -> new AppException(ErrorCode.NOTIFICATION_NOT_FOUND));
    return NotificationResponse.from(notification);
  }

  public Page<NotificationResponse> getByReceiver(String userId, Pageable pageable) {
    return mongoRepository.findByReceiver(userId, pageable)
        .map(NotificationPersistenceMapper::toDomain)
        .map(NotificationResponse::from);
  }
}
