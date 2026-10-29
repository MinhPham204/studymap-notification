package com.memap.notificationservice.service.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.memap.notificationservice.config.NotificationStreamProperties;
import com.memap.notificationservice.repository.*;
import com.memap.notificationservice.repository.document.NotificationDocument;
import com.memap.notificationservice.service.NotificationPubSubPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.*;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class LearningAlertConsumerTest {
    @Test void stableEventDedupKeepsPrivateDetailsOutOfInboxAndPush() {
        var redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked") StreamOperations<String, Object, Object> stream = mock(StreamOperations.class);
        when(redis.opsForStream()).thenReturn(stream);
        var repository = mock(NotificationMongoRepository.class); var templates = mock(NotificationTemplateMongoRepository.class);
        var push = mock(NotificationPubSubPublisher.class); when(repository.insert(any(NotificationDocument.class))).thenAnswer(i -> i.getArgument(0));
        var consumer = new NotificationStreamConsumer(redis, new NotificationStreamProperties(), repository, templates, push, new ObjectMapper());
        Map<Object, Object> values = new HashMap<>(Map.of("template_key", "CLASS_LEARNING_ALERT", "origin_service", "roadmap-service", "receiver_user_id", "s1",
                "reference_type", "CLASS_LEARNING_ALERT", "reference_id", "c1:a1", "metadata", "{\"eventId\":\"a1\",\"alertType\":\"DUE_SOON\",\"body\":\"Private details\"}"));
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of("1-0")));
        var capture = org.mockito.ArgumentCaptor.forClass(NotificationDocument.class); verify(repository).insert(capture.capture());
        assertThat(capture.getValue().getContent()).contains("24 hours").doesNotContain("Private details");
        assertThat(capture.getValue().getReferenceId()).isEqualTo("c1:a1");
        assertThat(capture.getValue().getStreamMessageId()).isEqualTo("class-learning-alert:a1");
        when(repository.existsByStreamMessageId("class-learning-alert:a1")).thenReturn(true);
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of("2-0")));
        verify(repository, times(1)).insert(any(NotificationDocument.class)); verify(push, times(1)).publish(any());
        // A racing worker can miss the exists check; the stable Mongo _id remains atomic without an optional index.
        when(repository.existsByStreamMessageId("class-learning-alert:a1")).thenReturn(false);
        when(repository.insert(any(NotificationDocument.class))).thenThrow(new org.springframework.dao.DuplicateKeyException("same stable id"));
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of("3-0")));
        verify(push, times(1)).publish(any()); verify(stream).acknowledge("notification_stream", "notification_group", "3-0");
    }
}
