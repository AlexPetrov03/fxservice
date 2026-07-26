package com.example.fxservice.provider;

import lombok.Getter;

/**
 * Raised when the provider does not quote a rate for the requested currency pair
 * (for example a valid ISO-4217 code the provider does not track).
 */
@Getter
public class CurrencyNotSupportedException extends RuntimeException {

    private final String from;
    private final String to;

    public CurrencyNotSupportedException(String from, String to) {
        super("No rate available for %s -> %s".formatted(from, to));
        this.from = from;
        this.to = to;
    }

}