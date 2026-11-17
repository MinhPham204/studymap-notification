package com.memap.notificationservice.service;

import java.util.Map;
import java.util.Optional;

/**
 * Fixed-wording content for Community notifications. Only the actor display name and a truncated post title are
 * interpolated; post/reply bodies and moderation reasons never reach the notification inbox.
 */
public final class CommunityNotificationContent {

  public static final String PREFIX = "COMMUNITY_";
  private static final int MAX_TITLE = 80;
  private static final int MAX_ACTOR = 50;

  private CommunityNotificationContent() {
  }

  public static boolean isCommunity(String templateKey) {
    return templateKey != null && templateKey.startsWith(PREFIX);
  }

  public static Optional<NotificationContent> build(String templateKey, Map<String, String> metadata) {
    if (!isCommunity(templateKey)) {
      return Optional.empty();
    }
    Map<String, String> data = metadata == null ? Map.of() : metadata;
    String actor = clean(data.get("actorName"), MAX_ACTOR, "Someone");
    String post = "“" + clean(data.get("postTitle"), MAX_TITLE, "a discussion") + "”";
    boolean revision = "REVISION".equals(data.get("kind"));
    return switch (templateKey) {
      case "COMMUNITY_REPLY_ON_POST" -> Optional.of(new NotificationContent("New reply on your post",
          actor + " replied to your post " + post + "."));
      case "COMMUNITY_REPLY_TO_REPLY" -> Optional.of(new NotificationContent("New reply to your comment",
          actor + " replied to your comment on " + post + "."));
      case "COMMUNITY_POST_APPROVED" -> Optional.of(revision
          ? new NotificationContent("Your edit was approved", "Your edit to " + post + " was approved.")
          : new NotificationContent("Your post was approved", "Your post " + post + " was approved."));
      case "COMMUNITY_POST_REJECTED" -> Optional.of(revision
          ? new NotificationContent("Your edit was rejected",
              "Your edit to " + post + " was rejected. Open the post to see the reason.")
          : new NotificationContent("Your post was rejected",
              "Your post " + post + " was rejected. Open the post to see the reason."));
      case "COMMUNITY_REPLY_ACCEPTED" -> Optional.of(new NotificationContent("Your answer was accepted",
          actor + " accepted your answer on " + post + "."));
      default -> Optional.empty();
    };
  }

  /** Strips markup and control characters, collapses whitespace and truncates; never returns blank. */
  static String clean(String value, int max, String fallback) {
    if (value == null) {
      return fallback;
    }
    String text = value.replaceAll("[<>\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
    if (text.isEmpty()) {
      return fallback;
    }
    return text.length() > max ? text.substring(0, max - 1).trim() + "…" : text;
  }
}
