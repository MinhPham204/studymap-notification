package com.memap.notificationservice.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
public enum ErrorCode {
  UNCATEGORIZED_EXCEPTION(9999, "Uncategorized error", HttpStatus.INTERNAL_SERVER_ERROR),
  // Authentication & Authorization errors
  UNAUTHENTICATED(3001, "Unauthenticated", HttpStatus.UNAUTHORIZED),
  ACCESS_DENIED(3002, "You do not have access to this resource", HttpStatus.FORBIDDEN),
  // Validation errors
  METHOD_ARGUMENT_NOT_VALID(3003, "Argument not valid", HttpStatus.BAD_REQUEST),
  INVALID_REQUEST(3004, "Invalid request", HttpStatus.BAD_REQUEST),
  METHOD_NOT_ALLOWED(3005, "Method not allowed", HttpStatus.METHOD_NOT_ALLOWED),
  // Notification related errors
  NOTIFICATION_NOT_FOUND(6003, "Notification not found", HttpStatus.NOT_FOUND),
  // Internal service errors
  INVALID_INTERNAL_KEY(6001, "Invalid or missing internal API key", HttpStatus.FORBIDDEN),
  INVALID_EVENT_TYPE(6002, "Invalid notification event type", HttpStatus.BAD_REQUEST),
  ;

  ErrorCode(int code, String message, HttpStatusCode statusCode) {
    this.code = code;
    this.message = message;
    this.statusCode = statusCode;
  }

  private final int code;
  private final String message;
  private final HttpStatusCode statusCode;
}
