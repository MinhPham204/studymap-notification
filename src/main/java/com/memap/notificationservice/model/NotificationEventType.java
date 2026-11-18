package com.memap.notificationservice.model;

import com.memap.notificationservice.exception.AppException;
import com.memap.notificationservice.exception.ErrorCode;

public enum NotificationEventType {

  // Roadmap events
  ROADMAP_SHARED,
  ROADMAP_ADDED_AS_MEMBER,
  ROADMAP_ROLE_ASSIGNED,
  ROADMAP_ACCESS_REMOVED,
  ROADMAP_UPDATED,
  ROADMAP_COMPLETED,
  CLASS_ANNOUNCEMENT,
  CLASS_LEARNING_ALERT,

  // Profile events
  PROFILE_WELCOME,
  PASSWORD_RESET_REQUESTED,
  PASSWORD_CHANGED,

  // AI service events
  AI_ROADMAP_GENERATED,
  AI_ROADMAP_GENERATION_FAILED,
  SUBSCRIPTION_EXPIRED,

  // Community events (roadmap-service, add-community-notifications)
  COMMUNITY_REPLY_ON_POST,
  COMMUNITY_REPLY_TO_REPLY,
  COMMUNITY_POST_APPROVED,
  COMMUNITY_POST_REJECTED,
  COMMUNITY_REPLY_ACCEPTED;

  public static NotificationEventType from(String value) {
    try {
      return valueOf(value.toUpperCase());
    } catch (IllegalArgumentException e) {
      throw new AppException(ErrorCode.INVALID_EVENT_TYPE);
    }
  }
}
