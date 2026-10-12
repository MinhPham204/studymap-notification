package com.memap.notificationservice.exception;

import com.memap.notificationservice.dto.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    /*
     * This method is address all exceptions
     */
    @ExceptionHandler(AsyncRequestTimeoutException.class)
    ResponseEntity<Void> handlingAsyncRequestTimeout(AsyncRequestTimeoutException exception) {
        // SSE connections time out normally; the controller's onTimeout/onCompletion
        // callbacks already handle cleanup — suppress any response here.
        return null;
    }

    @ExceptionHandler(value = Exception.class)
    ResponseEntity<ApiResponse<Void>> handlingRuntimeException(Exception exception) {
        log.error("Uncategorized exception", exception);
        ApiResponse<Void> apiResponse = ApiResponse.<Void>builder()
                .code(ErrorCode.UNCATEGORIZED_EXCEPTION.getCode())
                .message(ErrorCode.UNCATEGORIZED_EXCEPTION.getMessage())
                .build();
        return ResponseEntity.badRequest().body(apiResponse);
    }

    /*
     * This method handles HTTP method not supported exceptions.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiResponse<Void>> handlingMethodNotSupportedException(
            HttpRequestMethodNotSupportedException exception) {
        log.warn(exception.getMessage());
        String message = String.format("Method '%s' is not supported. Supported methods: %s",
                exception.getMethod(),
                exception.getSupportedHttpMethods());
        ApiResponse<Void> apiResponse = ApiResponse.<Void>builder()
                .code(ErrorCode.METHOD_NOT_ALLOWED.getCode())
                .message(message)
                .build();
        return ResponseEntity.status(ErrorCode.METHOD_NOT_ALLOWED.getStatusCode()).body(apiResponse);
    }

    /*
     * This method is address for customize exception.
     */
    @ExceptionHandler(value = AppException.class)
    ResponseEntity<ApiResponse<Void>> handlingAppException(AppException exception) {
        ErrorCode errorCode = exception.getErrorCode();
        ApiResponse<Void> apiResponse = ApiResponse.<Void>builder().code(errorCode.getCode())
                .message(errorCode.getMessage())
                .build();
        return ResponseEntity.status(errorCode.getStatusCode()).body(apiResponse);
    }

    /*
     * This handler is handle method argument in controller. It must be valid with
     * validator.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidationException(MethodArgumentNotValidException ex) {
        ApiResponse<Void> apiResponse = new ApiResponse<>();
        apiResponse.setCode(ErrorCode.METHOD_ARGUMENT_NOT_VALID.getCode());

        String defaultMessage = ErrorCode.METHOD_ARGUMENT_NOT_VALID.getMessage();
        FieldError fieldError = ex.getFieldError();
        if (fieldError == null) {
            apiResponse.setMessage(defaultMessage);
            return ResponseEntity.badRequest().body(apiResponse);
        }

        String errorMessage = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(FieldError::getDefaultMessage)
                .toList()
                .toString();
        errorMessage = errorMessage.isBlank() ? defaultMessage : errorMessage;
        apiResponse.setMessage(errorMessage);
        return ResponseEntity.badRequest().body(apiResponse);
    }

    /*
     * This method is address for customize exception.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidEnum(HttpMessageNotReadableException ex) {
        String message = ErrorCode.METHOD_ARGUMENT_NOT_VALID.getMessage();

        Throwable cause = ex.getCause();
        if (cause instanceof InvalidFormatException ife) {
            if (ife.getTargetType().isEnum()) {
                Object invalidValue = ife.getValue();
                Object[] acceptedValues = ife.getTargetType().getEnumConstants();

                message = String.format(
                        "Invalid value '%s'. Accepted values are: %s",
                        invalidValue,
                        java.util.Arrays.toString(acceptedValues));
            }
        }

        ApiResponse<Void> apiResponse = ApiResponse.<Void>builder()
                .code(ErrorCode.METHOD_ARGUMENT_NOT_VALID.getCode())
                .message(message)
                .build();
        return ResponseEntity.badRequest().body(apiResponse);
    }
}
