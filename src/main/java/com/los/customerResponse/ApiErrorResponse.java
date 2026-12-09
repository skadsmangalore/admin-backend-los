package com.los.customerResponse;
import java.time.LocalDateTime;
import java.util.List;
public record ApiErrorResponse(LocalDateTime timestamp, int status, String errorCode, String message, List<FieldError> fieldErrors) {
    public record FieldError(String field, String message) {}
}
