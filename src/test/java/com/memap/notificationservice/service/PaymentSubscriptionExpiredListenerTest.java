package com.memap.notificationservice.service;

import com.memap.notificationservice.dto.InternalNotificationRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PaymentSubscriptionExpiredListenerTest {
    @Mock SendNotificationService sendNotificationService;

    @Test
    void mapsPaymentEventToOwnerNotificationWithStableId() {
        var listener = new PaymentSubscriptionExpiredListener(sendNotificationService);
        listener.onSubscriptionExpired(Map.of("eventId", "event-1", "userId", "user-1",
                "subscriptionId", "subscription-1", "planType", "PRO", "periodEnd", "2026-11-04T12:00:00Z"));

        ArgumentCaptor<InternalNotificationRequest> captor = ArgumentCaptor.forClass(InternalNotificationRequest.class);
        verify(sendNotificationService).sendInternal(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo("SUBSCRIPTION_EXPIRED");
        assertThat(captor.getValue().receiverId()).isEqualTo("user-1");
        assertThat(captor.getValue().eventId()).isEqualTo("event-1");
        assertThat(captor.getValue().metadata()).containsEntry("billingPath", "/billing")
                .containsEntry("referenceId", "subscription-1");
    }
}
