package com.memap.notificationservice.service;

import com.memap.notificationservice.exception.ErrorCode;
import com.memap.notificationservice.exception.AppException;
import com.memap.notificationservice.model.Notification;
import com.memap.notificationservice.repository.NotificationMongoRepository;
import com.memap.notificationservice.repository.mapper.NotificationPersistenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MarkAsReadService {

    private final NotificationMongoRepository mongoRepository;

    public void markAsRead(String notificationId, String userId) {
        Notification notification = mongoRepository.findById(notificationId)
                .map(NotificationPersistenceMapper::toDomain)
                .filter(n -> n.getReceiver().equals(userId))
                .orElseThrow(() -> new AppException(ErrorCode.NOTIFICATION_NOT_FOUND));
        notification.markAsRead();
        mongoRepository.save(NotificationPersistenceMapper.toDocument(notification));
    }

    public void markAsUnread(String notificationId, String userId) {
        Notification notification = mongoRepository.findById(notificationId)
                .map(NotificationPersistenceMapper::toDomain)
                .filter(n -> n.getReceiver().equals(userId))
                .orElseThrow(() -> new AppException(ErrorCode.NOTIFICATION_NOT_FOUND));
        notification.markAsUnread();
        mongoRepository.save(NotificationPersistenceMapper.toDocument(notification));
    }

    public void markAllAsRead(String userId) {
        List<Notification> unread = mongoRepository.findByReceiverAndReadFalse(userId)
                .stream()
                .map(NotificationPersistenceMapper::toDomain)
                .toList();
        unread.forEach(Notification::markAsRead);
        mongoRepository.saveAll(unread.stream()
                .map(NotificationPersistenceMapper::toDocument)
                .toList());
    }
}
