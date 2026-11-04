package com.memap.notificationservice.service;

import com.memap.notificationservice.dto.InternalNotificationRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PaymentSubscriptionExpiredListener {
    private final SendNotificationService sendNotificationService;

    @RabbitListener(queues = "${notification.payment-events.queue:notification-payment-events}")
    public void onSubscriptionExpired(Map<String, Object> event) {
        String eventId = text(event.get("eventId"));
        String userId = text(event.get("userId"));
        if (!StringUtils.hasText(eventId) || !StringUtils.hasText(userId)) {
            throw new IllegalArgumentException("Subscription expiry event requires eventId and userId");
        }
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("planType", text(event.get("planType")));
        metadata.put("periodEnd", text(event.get("periodEnd")));
        metadata.put("referenceType", "subscription");
        metadata.put("referenceId", text(event.get("subscriptionId")));
        metadata.put("billingPath", "/billing");
        sendNotificationService.sendInternal(new InternalNotificationRequest(
                "SUBSCRIPTION_EXPIRED", userId, "payment-service", metadata, eventId));
    }

    private String text(Object value) {
        return value == null ? null : value.toString();
    }
}
