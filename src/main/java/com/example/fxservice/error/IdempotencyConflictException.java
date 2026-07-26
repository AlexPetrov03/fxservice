package com.example.fxservice.error;

/**
 * Raised when an Idempotency-Key is replayed with a request payload that differs
 * from the original (different currencies or amount). Returned as 409 CONFLICT so
 * a caller cannot silently receive a stale response for a different request.
 */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String idempotencyKey) {
        super("Idempotency-Key '%s' was already used with a different request payload"
                .formatted(idempotencyKey));
    }
}