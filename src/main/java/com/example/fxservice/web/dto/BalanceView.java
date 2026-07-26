package com.example.fxservice.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "A client's balance in a single currency")
public record BalanceView(
        @Schema(example = "USD") String currency,
        @Schema(example = "9900.00") BigDecimal amount) {
}