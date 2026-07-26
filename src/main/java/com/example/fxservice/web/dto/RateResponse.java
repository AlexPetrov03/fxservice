package com.example.fxservice.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "Current exchange rate between two currencies")
public record RateResponse(
        @Schema(example = "USD") String from,
        @Schema(example = "EUR") String to,
        @Schema(example = "0.87658") BigDecimal rate,
        Instant timestamp) {
}