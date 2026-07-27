package com.example.fxservice.web.error;

import com.example.fxservice.error.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "Consistent error response body")
public record ApiError(
        ErrorCode code,
        String message,
        Instant timestamp,
        String path,
        List<FieldViolation> details) {

    public record FieldViolation(String field, String message) {
    }
}