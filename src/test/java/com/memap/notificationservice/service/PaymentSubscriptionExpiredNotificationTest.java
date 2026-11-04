package com.memap.notificationservice.service;

import com.memap.notificationservice.dto.InternalNotificationRequest;
import com.memap.notificationservice.model.Channel;
import com.memap.notificationservice.repository.NotificationMongoRepository;
import com.memap.notificationservice.repository.document.NotificationDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentSubscriptionExpiredNotificationTest {
    @Mock NotificationMongoRepository repository;
    @Mock NotificationPubSubPublisher publisher;

    @Test
    void createsInAppNotificationOnceForStablePaymentEventId() {
        Instant createdAt = Instant.parse("2026-11-04T12:00:00Z");
        NotificationDocument saved = NotificationDocument.builder().id("notification-1")
                .title("Your PRO plan has expired")
                .content("Your account is now on the FREE plan. Choose a PRO plan to restore paid limits.")
                .sender("payment-service").receiver("user-1").channel(Channel.SYSTEM)
                .streamMessageId("event:subscription-expired:sub-1:123").referenceType("subscription")
                .referenceId("sub-1").build();
        saved.setCreatedAt(createdAt);
        when(repository.findByStreamMessageId("event:subscription-expired:sub-1:123"))
                .thenReturn(Optional.empty(), Optional.of(saved));
        when(repository.save(any())).thenReturn(saved);
        SendNotificationService service = new SendNotificationService(repository,
                new NotificationContentBuilder(), publisher);
        InternalNotificationRequest request = new InternalNotificationRequest("SUBSCRIPTION_EXPIRED", "user-1",
                "payment-service", Map.of("referenceType", "subscription", "referenceId", "sub-1"),
                "subscription-expired:sub-1:123");

        var first = service.sendInternal(request);
        var retry = service.sendInternal(request);

        assertThat(first.id()).isEqualTo("notification-1");
        assertThat(retry.id()).isEqualTo(first.id());
        verify(repository, times(1)).save(any());
        verify(publisher, times(1)).publish(any());
    }

    @Test
    void duplicateKeyRaceReturnsPersistedNotificationWithoutPublishingTwice() {
        NotificationDocument saved = NotificationDocument.builder().id("notification-1")
                .title("Your PRO plan has expired").content("expired").sender("payment-service")
                .receiver("user-1").channel(Channel.SYSTEM).streamMessageId("event:event-1").build();
        saved.setCreatedAt(Instant.now());
        when(repository.findByStreamMessageId("event:event-1"))
                .thenReturn(Optional.empty(), Optional.of(saved));
        when(repository.save(any())).thenThrow(new DuplicateKeyException("duplicate event id"));
        SendNotificationService service = new SendNotificationService(repository,
                new NotificationContentBuilder(), publisher);

        var response = service.sendInternal(new InternalNotificationRequest("SUBSCRIPTION_EXPIRED", "user-1",
                "payment-service", Map.of(), "event-1"));

        assertThat(response.id()).isEqualTo("notification-1");
        verifyNoInteractions(publisher);
    }
}
