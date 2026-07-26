package com.example.fxservice.error;

/**
 * Stable, machine-readable error codes returned in error response bodies.
 */
public enum ErrorCode {
    VALIDATION_ERROR,
    MALFORMED_REQUEST,
    CLIENT_NOT_FOUND,
    BALANCE_NOT_FOUND,
    INSUFFICIENT_FUNDS,
    IDEMPOTENCY_CONFLICT,
    CURRENCY_NOT_SUPPORTED,
    PROVIDER_UNAVAILABLE,
    INTERNAL_ERROR
}