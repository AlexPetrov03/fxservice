package com.example.fxservice.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CurrencyCodeValidatorTest {

    private final CurrencyCodeValidator validator = new CurrencyCodeValidator();

    @Test
    void acceptsValidIsoCode() {
        assertThat(validator.isValid("USD", null)).isTrue();
    }

    @Test
    void acceptsLowercaseCode() {
        assertThat(validator.isValid("eur", null)).isTrue();
    }

    @Test
    void rejectsUnknownCode() {
        assertThat(validator.isValid("ZZZ", null)).isFalse();
    }

    @Test
    void nullPassesForNotNullToEnforce() {
        assertThat(validator.isValid(null, null)).isTrue();
    }
}