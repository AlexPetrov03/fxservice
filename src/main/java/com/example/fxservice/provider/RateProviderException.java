package com.example.fxservice.provider;

/**
 * Raised when the external FX provider is unavailable, times out, or returns an
 * unexpected error. Surfaced to the caller as a provider-failure response rather
 * than a stack trace.
 */
public class RateProviderException extends RuntimeException {

    public RateProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}