package com.example.fxservice.web.dto;

import com.example.fxservice.validation.CurrencyCode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

@Schema(description = "Request to convert an amount from one currency to another")
public record ConversionRequest(
        @Schema(example = "USD", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @CurrencyCode String sourceCurrency,

        @Schema(example = "EUR", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @CurrencyCode String targetCurrency,

        @Schema(example = "100.00", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @Positive
        @Digits(integer = 15, fraction = 2, message = "amount must have at most 2 decimal places")
        @DecimalMax(value = "1000000000", message = "amount exceeds the maximum allowed")
        BigDecimal amount) {
}