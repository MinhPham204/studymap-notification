package com.memap.notificationservice.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** Fixed wording: do not render lesson text, answers or arbitrary metadata into the inbox. */
public final class ClassLearningNotificationContent {
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'UTC+7'")
      .withZone(ZoneId.of("Asia/Bangkok"));
  private ClassLearningNotificationContent() {}

  public static NotificationContent build(Map<String, String> metadata) {
    String deadline = "";
    try { deadline = " Deadline: " + TIME.format(Instant.parse(metadata.get("deadlineAt"))) + "."; }
    catch (RuntimeException unavailable) { /* Older events may not carry an exact deadline. */ }
    return switch (metadata.getOrDefault("alertType", "")) {
      case "ASSIGNMENT_REVIEWED" -> new NotificationContent("Assignment reviewed",
          "Your teacher reviewed your submission. Open the assignment to see your grade and feedback.");
      case "DEADLINE_ASSIGNED" -> new NotificationContent("New learning deadline",
          "Your teacher assigned or updated a deadline. Complete your work within the assigned time."
              + deadline + " Open the class roadmap to see all deadlines.");
      case "DEADLINE_REMOVED" -> new NotificationContent("Learning deadline updated",
          "Your teacher removed the learning deadlines. Open the class roadmap to review its schedule.");
      case "DUE_SOON" -> new NotificationContent("Learning deadline approaching",
          "A class learning deadline is due within 24 hours." + deadline + " Open the class roadmap to review your work.");
      case "OVERDUE" -> new NotificationContent("Learning deadline passed",
          "A class learning deadline has passed." + deadline + " Open the class roadmap to review your work.");
      default -> new NotificationContent("Class learning update", "Open the class roadmap to review its schedule.");
    };
  }
}
