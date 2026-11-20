package com.memap.notificationservice.repository.init;

import com.memap.notificationservice.model.Channel;
import com.memap.notificationservice.model.NotificationType;
import com.memap.notificationservice.repository.document.NotificationDocument;
import com.memap.notificationservice.repository.document.NotificationTemplateDocument;
import com.memap.notificationservice.repository.NotificationTemplateMongoRepository;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class MongoPersistenceInitializer implements ApplicationRunner {

        private final MongoTemplate mongoTemplate;
        private final NotificationTemplateMongoRepository templateRepository;

        @Value("${app.mongodb.initialize-on-startup:true}")
        private boolean initializeOnStartup;

        @Override
        public void run(ApplicationArguments args) {
                if (!initializeOnStartup) {
                        return;
                }

                mongoTemplate.executeCommand(new Document("ping", 1));
                ensureNotificationIndexes();
                ensureTemplateIndexes();
                seedDefaultTemplates();
        }

        private void ensureNotificationIndexes() {
                mongoTemplate.indexOps(NotificationDocument.class)
                                .createIndex(new Index()
                                                .on("receiver", Sort.Direction.ASC)
                                                .on("createdAt", Sort.Direction.DESC)
                                                .named("idx_notifications_receiver_created_at_desc"));
        }

        private void ensureTemplateIndexes() {
                mongoTemplate.indexOps(NotificationTemplateDocument.class)
                                .createIndex(new Index().on("template_key", Sort.Direction.ASC).unique());
        }

        private void seedDefaultTemplates() {
                for (NotificationTemplateDocument template : defaultTemplates()) {
                        templateRepository.findByTemplateKey(template.getTemplateKey())
                                        .orElseGet(() -> templateRepository.save(template));
                }
        }

        private List<NotificationTemplateDocument> defaultTemplates() {
                return List.of(
                                template("SYSTEM_ANNOUNCEMENT", "System Announcement", "{{message}}", Channel.SYSTEM,
                                                NotificationType.SYSTEM),
                                template("SYSTEM_MAINTENANCE", "Scheduled Maintenance",
                                                "System maintenance scheduled at {{scheduledAt}}. {{message}}",
                                                Channel.SYSTEM,
                                                NotificationType.SYSTEM),
                                template("ROADMAP_COMPLETED", "Roadmap Completed",
                                                "Congratulations! You have completed the roadmap \"{{roadmapName}}\".",
                                                Channel.SYSTEM,
                                                NotificationType.ROADMAP),
                                // A2.2: ROADMAP_SHARED adds {{role}}
                                template("ROADMAP_SHARED", "Roadmap Shared With You",
                                                "{{senderName}} shared the roadmap \"{{roadmapName}}\" with you as {{role}}.",
                                                Channel.SYSTEM,
                                                NotificationType.ROADMAP),
                                template("ROADMAP_ADDED_AS_MEMBER", "You've been added to a roadmap",
                                                "You've been added to {{roadmapName}} as {{role}}.",
                                                Channel.SYSTEM,
                                                NotificationType.ROADMAP),
                                template("ROADMAP_NODE_COMPLETED", "Node Completed",
                                                "You completed the node \"{{nodeName}}\" in roadmap \"{{roadmapName}}\".",
                                                Channel.SYSTEM,
                                                NotificationType.ROADMAP),
                                template("QUIZ_COMPLETED", "Quiz Completed",
                                                "You scored {{score}}% on the quiz \"{{quizName}}\".",
                                                Channel.SYSTEM, NotificationType.QUIZ),
                                template("QUIZ_NEW_AVAILABLE", "New Quiz Available",
                                                "A new quiz \"{{quizName}}\" is available for you.",
                                                Channel.SYSTEM, NotificationType.QUIZ),
                                template("PAYMENT_SUCCESS", "Payment Successful",
                                                "Your payment of {{amount}} {{currency}} was successful. Order ID: {{orderId}}.",
                                                Channel.SYSTEM,
                                                NotificationType.PAYMENT),
                                template("PAYMENT_FAILED", "Payment Failed",
                                                "Your payment of {{amount}} {{currency}} failed. Please try again.",
                                                Channel.SYSTEM, NotificationType.PAYMENT),
                                template("PROFILE_UPDATED", "Profile Updated",
                                                "Your profile has been updated successfully.",
                                                Channel.SYSTEM,
                                                NotificationType.PROFILE),
                                template("PROFILE_WELCOME", "Welcome to StudyMap",
                                                "Welcome {{name}}! Your account has been created successfully.",
                                                Channel.SYSTEM, NotificationType.PROFILE),
                                // A2.3: 4 missing seeds
                                template("PASSWORD_CHANGED", "Password Changed",
                                                "Your password was changed successfully. If you did not make this change, please contact support immediately.",
                                                Channel.SYSTEM, NotificationType.PROFILE),
                                template("PASSWORD_RESET_REQUESTED", "Password Reset Requested",
                                                "A password reset was requested for your account. Use this code: {{resetCode}}. It expires in {{expiresIn}}.",
                                                Channel.SYSTEM, NotificationType.PROFILE),
                                template("ROADMAP_ROLE_ASSIGNED", "Role Assigned on Roadmap",
                                                "You have been assigned the role \"{{role}}\" on the roadmap \"{{roadmapName}}\" by {{senderName}}.",
                                                Channel.SYSTEM, NotificationType.ROADMAP),
                                template("ROADMAP_ACCESS_REMOVED", "Roadmap Access Removed",
                                                "Your access to the roadmap \"{{roadmapName}}\" has been removed by {{senderName}}.",
                                                Channel.SYSTEM, NotificationType.ROADMAP),
                                template("ROADMAP_UPDATED", "Roadmap updated",
                                                "{{changeSummary}} Open the roadmap to see the current content.",
                                                Channel.SYSTEM, NotificationType.ROADMAP));
        }

        private NotificationTemplateDocument template(
                        String templateKey,
                        String title,
                        String content,
                        Channel channel,
                        NotificationType notificationType) {
                return NotificationTemplateDocument.builder()
                                .id(UUID.randomUUID().toString())
                                .templateKey(templateKey)
                                .title(title)
                                .content(content)
                                .channel(channel)
                                .notificationType(notificationType)
                                .build();
        }
}
