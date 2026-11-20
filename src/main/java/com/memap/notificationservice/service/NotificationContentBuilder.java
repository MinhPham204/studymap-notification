package com.memap.notificationservice.service;

import com.memap.notificationservice.model.NotificationEventType;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

/**
 * Builds notification title and content from an event type and metadata map.
 * Placeholders in templates use {{key}} syntax and are replaced with
 * the corresponding value from the metadata map.
 */
@Component
public class NotificationContentBuilder {

  private static final Map<NotificationEventType, NotificationContent> TEMPLATES = new EnumMap<>(
      NotificationEventType.class);

  static {
    TEMPLATES.put(NotificationEventType.CLASS_ANNOUNCEMENT,
        new NotificationContent("New class announcement", "Open your class to read the announcement."));
    TEMPLATES.put(NotificationEventType.ROADMAP_SHARED,
        new NotificationContent(
            "{{senderName}} shared a roadmap with you",
            "{{senderName}} shared roadmap {{roadmapName}} with you"));
    TEMPLATES.put(NotificationEventType.ROADMAP_ADDED_AS_MEMBER,
        new NotificationContent(
            "You've been added to a roadmap",
            "You've been added to {{roadmapName}} as {{role}}"));
    TEMPLATES.put(NotificationEventType.ROADMAP_ROLE_ASSIGNED,
        new NotificationContent(
            "Your role has been updated",
            "Your role in {{roadmapName}} has been changed to {{role}}"));
    TEMPLATES.put(NotificationEventType.ROADMAP_ACCESS_REMOVED,
        new NotificationContent(
            "Your roadmap access has been removed",
            "Your access to {{roadmapName}} has been removed"));
    TEMPLATES.put(NotificationEventType.ROADMAP_COMPLETED,
        new NotificationContent(
            "Roadmap completed!",
            "Congratulations! You completed {{roadmapName}}"));
    TEMPLATES.put(NotificationEventType.PROFILE_WELCOME,
        new NotificationContent(
            "Welcome to StudyMap!",
            "Welcome to StudyMap, {{name}}!"));
    TEMPLATES.put(NotificationEventType.PASSWORD_RESET_REQUESTED,
        new NotificationContent(
            "Password reset requested",
            "A password reset was requested for your account"));
    TEMPLATES.put(NotificationEventType.PASSWORD_CHANGED,
        new NotificationContent(
            "Password changed",
            "Your password has been changed successfully"));
    TEMPLATES.put(NotificationEventType.AI_ROADMAP_GENERATED,
        new NotificationContent(
            "Your AI roadmap is ready",
            "Your AI-generated roadmap {{roadmapName}} is ready"));
    TEMPLATES.put(NotificationEventType.AI_ROADMAP_GENERATION_FAILED,
        new NotificationContent(
            "AI roadmap generation failed",
            "AI roadmap generation failed. Please try again"));
    TEMPLATES.put(NotificationEventType.SUBSCRIPTION_EXPIRED,
        new NotificationContent(
            "Your PRO plan has expired",
            "Your account is now on the FREE plan. Choose a PRO plan to restore paid limits."));
  }

  public NotificationContent build(NotificationEventType eventType, Map<String, Object> metadata) {
    NotificationContent template = TEMPLATES.get(eventType);
    return new NotificationContent(
        substitute(template.title(), metadata),
        substitute(template.content(), metadata));
  }

  private String substitute(String template, Map<String, Object> metadata) {
    if (metadata == null || metadata.isEmpty()) {
      return template;
    }
    String result = template;
    for (Map.Entry<String, Object> entry : metadata.entrySet()) {
      String placeholder = "{{" + entry.getKey() + "}}";
      String value = entry.getValue() != null ? entry.getValue().toString() : "";
      result = result.replace(placeholder, value);
    }
    return result;
  }
}
