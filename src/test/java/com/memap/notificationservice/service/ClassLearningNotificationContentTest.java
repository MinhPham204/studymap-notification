package com.memap.notificationservice.service;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class ClassLearningNotificationContentTest {
  @Test void assignmentReviewKeepsTheResultInsideTheAssignment() {
    var content = ClassLearningNotificationContent.build(Map.of(
        "alertType", "ASSIGNMENT_REVIEWED", "feedback", "PRIVATE FEEDBACK"));
    assertThat(content.title()).isEqualTo("Assignment reviewed");
    assertThat(content.content()).contains("Open the assignment").doesNotContain("PRIVATE FEEDBACK");
  }

  @Test void assignedDeadlineShowsLocalTimeWithoutRenderingPrivateMetadata() {
    var content = ClassLearningNotificationContent.build(Map.of(
        "alertType", "DEADLINE_ASSIGNED", "deadlineAt", "2026-11-19T03:30:00Z",
        "body", "PRIVATE LESSON", "answer", "PRIVATE ANSWER"));
    assertThat(content.title()).isEqualTo("New learning deadline");
    assertThat(content.content()).contains("19/11/2026 10:30 UTC+7", "teacher", "Complete your work")
        .doesNotContain("PRIVATE LESSON", "PRIVATE ANSWER");
  }
  @Test void removedDeadlineDoesNotTellStudentsTheyHaveANewDeadline() {
    var content = ClassLearningNotificationContent.build(Map.of("alertType", "DEADLINE_REMOVED"));
    assertThat(content.content()).contains("removed").doesNotContain("Deadline:", "Complete your work");
  }
  @Test void malformedLegacyDateStillProducesUsableReminder() {
    var content = ClassLearningNotificationContent.build(Map.of("alertType", "OVERDUE", "deadlineAt", "invalid"));
    assertThat(content.content()).contains("deadline has passed").doesNotContain("invalid");
  }
}
