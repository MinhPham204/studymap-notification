# Exception Handling

Package: `com.memap.notificationservice.exception`

## Error Handling Map (ASCII)

```text
Exception thrown
    |
    v
+-------------------------+
| GlobalExceptionHandler  |
+-------------------------+
   |-- AppException ------------------> errorCode status/code/message
   |-- MethodArgumentNotValidException -> code 3003
   |-- HttpRequestMethodNotSupported --> code 3005
   |-- HttpMessageNotReadable ---------> code 3003
   |-- Exception (fallback) -----------> code 9999
```

## Classes

### AppException

- Custom runtime exception containing `ErrorCode`

### ErrorCode

Defines application error contract:

- `UNCATEGORIZED_EXCEPTION` (9999, 500)
- `UNAUTHENTICATED` (3001, 401)
- `ACCESS_DENIED` (3002, 403)
- `METHOD_ARGUMENT_NOT_VALID` (3003, 400)
- `INVALID_REQUEST` (3004, 400)
- `METHOD_NOT_ALLOWED` (3005, 405)
- `NOTIFICATION_NOT_FOUND` (6003, 404)
- `INVALID_INTERNAL_KEY` (6001, 403)
- `INVALID_EVENT_TYPE` (6002, 400)

### GlobalExceptionHandler

- Central `@RestControllerAdvice`
- Returns `ApiResponse<Void>` with standardized `code` and `message`
- Handles validation, method mismatch, unreadable body, domain exceptions, and fallback exceptions
