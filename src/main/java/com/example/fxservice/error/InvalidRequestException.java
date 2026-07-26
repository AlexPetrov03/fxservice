package com.example.fxservice.error;

/**
 * Raised for a deliberate, caller-facing bad request (HTTP 400) such as
 * same-currency conversions or a history query with no filter. Kept distinct
 * from {@link IllegalArgumentException} so that an accidental IAE from deeper
 * code is reported as a server error, not blamed on the caller.
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}