package com.memap.notificationservice.service.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.memap.notificationservice.config.NotificationStreamProperties;
import com.memap.notificationservice.repository.NotificationMongoRepository;
import com.memap.notificationservice.repository.NotificationTemplateMongoRepository;
import com.memap.notificationservice.repository.document.NotificationDocument;
import com.memap.notificationservice.service.NotificationPubSubPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.StreamOperations;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class ClassAnnouncementConsumerTest {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"c1:a1:s1", "v2:revision0-enrollment1", "v2:revision1-enrollment1"})
    void classEventsPersistGenericContentAndDeduplicateAcrossTransportRetries(String eventId) {
        var redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked") StreamOperations<String, Object, Object> stream = mock(StreamOperations.class);
        when(redis.opsForStream()).thenReturn(stream);
        var repository = mock(NotificationMongoRepository.class);
        var templates = mock(NotificationTemplateMongoRepository.class);
        var push = mock(NotificationPubSubPublisher.class);
        when(templates.findByTemplateKey("CLASS_ANNOUNCEMENT")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var consumer = new NotificationStreamConsumer(redis, new NotificationStreamProperties(), repository, templates, push, new ObjectMapper());
        Map<Object, Object> values = new HashMap<>(Map.of("template_key", "CLASS_ANNOUNCEMENT", "origin_service", "roadmap-service",
                "receiver_user_id", "s1", "reference_type", "CLASS", "reference_id", "c1",
                "metadata", "{\"eventId\":\"" + eventId + "\",\"body\":\"Private body\"}"));
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of("1-0")));
        var document = org.mockito.ArgumentCaptor.forClass(NotificationDocument.class);
        verify(repository).save(document.capture());
        assertThat(document.getValue().getTitle()).isEqualTo("New class announcement");
        assertThat(document.getValue().getContent()).doesNotContain("Private body", "eventId");
        assertThat(document.getValue().getReferenceType()).isEqualTo("CLASS");
        assertThat(document.getValue().getReferenceId()).isEqualTo("c1");
        assertThat(document.getValue().getStreamMessageId()).isEqualTo("class-announcement:" + eventId);
        when(repository.existsByStreamMessageId("class-announcement:" + eventId)).thenReturn(true);
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of("2-0")));
        verify(repository, times(1)).save(any()); verify(push, times(1)).publish(any());
        verify(stream).acknowledge("notification_stream", "notification_group", "1-0");
        verify(stream).acknowledge("notification_stream", "notification_group", "2-0");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ROADMAP", "CLASS_ALLOCATION"})
    void roadmapUpdatesUseStableEventIdentityForRetryDeduplication(String referenceType) {
        var redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked") StreamOperations<String, Object, Object> stream = mock(StreamOperations.class);
        when(redis.opsForStream()).thenReturn(stream);
        var repository = mock(NotificationMongoRepository.class);
        var templates = mock(NotificationTemplateMongoRepository.class);
        var push = mock(NotificationPubSubPublisher.class);
        when(templates.findByTemplateKey("ROADMAP_UPDATED")).thenReturn(Optional.of(
                com.memap.notificationservice.repository.document.NotificationTemplateDocument.builder()
                        .templateKey("ROADMAP_UPDATED").title("Roadmap updated")
                        .content("{{changeSummary}} Open the roadmap.")
                        .channel(com.memap.notificationservice.model.Channel.SYSTEM).build()));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var consumer = new NotificationStreamConsumer(redis, new NotificationStreamProperties(), repository, templates, push, new ObjectMapper());
        String referenceId = referenceType.equals("ROADMAP") ? "roadmap-1" : "{\"classId\":\"class-1\",\"allocationId\":\"alloc-1\",\"roadmapId\":\"roadmap-1\"}";
        Map<Object, Object> values = new HashMap<>(Map.of("template_key", "ROADMAP_UPDATED", "origin_service", "roadmap-service",
                "receiver_user_id", "learner-1", "reference_type", referenceType, "reference_id", referenceId,
                "metadata", "{\"eventId\":\"evt-1:alloc-1:learner-1\",\"changeSummary\":\"A learning topic was updated.\"}"));
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of("3-0")));
        var document = org.mockito.ArgumentCaptor.forClass(NotificationDocument.class);
        verify(repository).save(document.capture());
        assertThat(document.getValue().getContent()).contains("A learning topic was updated")
                .doesNotContain("evt-1", "answer");
        assertThat(document.getValue().getStreamMessageId()).isEqualTo("roadmap_updated:evt-1:alloc-1:learner-1");
        assertThat(document.getValue().getReferenceId()).isEqualTo(referenceId);
        assertThat(document.getValue().getReferenceType()).isEqualTo(referenceType);
        when(repository.existsByStreamMessageId("roadmap_updated:evt-1:alloc-1:learner-1")).thenReturn(true);
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of("4-0")));
        verify(repository, times(1)).save(any());
        verify(push, times(1)).publish(any());
    }
}
