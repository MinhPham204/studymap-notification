package com.memap.notificationservice.service.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.memap.notificationservice.config.NotificationStreamProperties;
import com.memap.notificationservice.exception.AppException;
import com.memap.notificationservice.model.NotificationEventType;
import com.memap.notificationservice.repository.NotificationMongoRepository;
import com.memap.notificationservice.repository.NotificationTemplateMongoRepository;
import com.memap.notificationservice.repository.document.NotificationDocument;
import com.memap.notificationservice.service.CommunityNotificationContent;
import com.memap.notificationservice.service.NotificationPubSubPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CommunityNotificationConsumerTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final StreamOperations<String, Object, Object> stream = mock(StreamOperations.class);
    private final NotificationMongoRepository repository = mock(NotificationMongoRepository.class);
    private final NotificationTemplateMongoRepository templates = mock(NotificationTemplateMongoRepository.class);
    private final NotificationPubSubPublisher push = mock(NotificationPubSubPublisher.class);
    private final NotificationStreamConsumer consumer;

    CommunityNotificationConsumerTest() {
        when(redis.opsForStream()).thenReturn(stream);
        when(templates.findByTemplateKey(anyString())).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        consumer = new NotificationStreamConsumer(redis, new NotificationStreamProperties(), repository, templates, push,
                new ObjectMapper());
    }

    private NotificationDocument process(String key, String receiver, String metadataJson, String recordId) {
        Map<Object, Object> values = new HashMap<>(Map.of("template_key", key, "origin_service", "roadmap-service",
                "receiver_user_id", receiver, "reference_type", "COMMUNITY_POST", "reference_id", "post-1",
                "metadata", metadataJson));
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of(recordId)));
        var captor = ArgumentCaptor.forClass(NotificationDocument.class);
        verify(repository, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void newEventTypesAreAcceptedAndUnknownOnesStillRejected() {
        for (String key : new String[]{"COMMUNITY_REPLY_ON_POST", "COMMUNITY_REPLY_TO_REPLY", "COMMUNITY_POST_APPROVED",
                "COMMUNITY_POST_REJECTED", "COMMUNITY_REPLY_ACCEPTED"}) {
            assertThat(NotificationEventType.from(key).name()).isEqualTo(key);
        }
        assertThatThrownBy(() -> NotificationEventType.from("COMMUNITY_UNKNOWN")).isInstanceOf(AppException.class);
    }

    @Test
    void replyOnPostUsesFixedWordingAndPointsToThePost() {
        var doc = process("COMMUNITY_REPLY_ON_POST", "author-1",
                "{\"eventId\":\"community-reply:r1:post\",\"actorName\":\"Binh\",\"postTitle\":\"How to learn Java\",\"body\":\"SECRET BODY\"}", "1-0");
        assertThat(doc.getTitle()).isEqualTo("New reply on your post");
        assertThat(doc.getContent()).contains("Binh", "How to learn Java").doesNotContain("SECRET BODY", "eventId");
        assertThat(doc.getReceiver()).isEqualTo("author-1");
        assertThat(doc.getReferenceType()).isEqualTo("COMMUNITY_POST");
        assertThat(doc.getReferenceId()).isEqualTo("post-1");
        assertThat(doc.getStreamMessageId()).isEqualTo("community:community-reply:r1:post");
        verify(push).publish(any());
    }

    @Test
    void everyTypeHasDistinctSafeContent() {
        Map<String, String> meta = Map.of("actorName", "Binh", "postTitle", "T");
        assertThat(CommunityNotificationContent.build("COMMUNITY_REPLY_TO_REPLY", meta).orElseThrow().title())
                .isEqualTo("New reply to your comment");
        assertThat(CommunityNotificationContent.build("COMMUNITY_POST_APPROVED", meta).orElseThrow().title())
                .isEqualTo("Your post was approved");
        assertThat(CommunityNotificationContent.build("COMMUNITY_POST_APPROVED", Map.of("kind", "REVISION", "postTitle", "T")).orElseThrow().title())
                .isEqualTo("Your edit was approved");
        assertThat(CommunityNotificationContent.build("COMMUNITY_POST_REJECTED", meta).orElseThrow().title())
                .isEqualTo("Your post was rejected");
        var rejectedEdit = CommunityNotificationContent.build("COMMUNITY_POST_REJECTED",
                Map.of("kind", "REVISION", "postTitle", "T", "reason", "Too short")).orElseThrow();
        assertThat(rejectedEdit.title()).isEqualTo("Your edit was rejected");
        assertThat(rejectedEdit.content()).doesNotContain("Too short");
        assertThat(CommunityNotificationContent.build("COMMUNITY_REPLY_ACCEPTED", meta).orElseThrow().title())
                .isEqualTo("Your answer was accepted");
        assertThat(CommunityNotificationContent.build("ROADMAP_SHARED", meta)).isEmpty();
    }

    @Test
    void missingOrHostileMetadataStillYieldsSafeContent() {
        var empty = CommunityNotificationContent.build("COMMUNITY_REPLY_ON_POST", Map.of()).orElseThrow();
        assertThat(empty.content()).contains("Someone", "a discussion");
        var hostile = CommunityNotificationContent.build("COMMUNITY_REPLY_ON_POST", Map.of(
                "actorName", "<img src=x onerror=alert(1)>", "postTitle", "x".repeat(300))).orElseThrow();
        assertThat(hostile.content()).doesNotContain("<", ">").hasSizeLessThan(220);
    }

    @Test
    void redeliveredEventCreatesOnlyOneNotification() {
        String meta = "{\"eventId\":\"community-accept:p1:r1\",\"actorName\":\"A\",\"postTitle\":\"T\"}";
        process("COMMUNITY_REPLY_ACCEPTED", "t1", meta, "1-0");
        when(repository.existsByStreamMessageId("community:community-accept:p1:r1")).thenReturn(true);
        Map<Object, Object> values = new HashMap<>(Map.of("template_key", "COMMUNITY_REPLY_ACCEPTED", "origin_service", "roadmap-service",
                "receiver_user_id", "t1", "reference_type", "COMMUNITY_POST", "reference_id", "post-1", "metadata", meta));
        consumer.processMessage(MapRecord.create("notification_stream", values).withId(RecordId.of("2-0")));
        verify(repository, times(1)).save(any());
        verify(push, times(1)).publish(any());
        verify(stream).acknowledge("notification_stream", "notification_group", "2-0");
    }

    @Test
    void eventWithoutEventIdFallsBackToStreamMessageId() {
        var doc = process("COMMUNITY_POST_APPROVED", "a1", "{\"actorName\":\"Admin\",\"postTitle\":\"T\"}", "9-0");
        assertThat(doc.getStreamMessageId()).isEqualTo("9-0");
    }
}
