package com.example.fxservice.web.dto;

import com.example.fxservice.domain.Conversion;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "A single conversion history entry")
public record ConversionSummary(
        String transactionId,
        String clientId,
        BigDecimal sourceAmount,
        String sourceCurrency,
        BigDecimal targetAmount,
        String targetCurrency,
        BigDecimal rate,
        Instant timestamp) {

    public static ConversionSummary from(Conversion c) {
        return new ConversionSummary(c.getTransactionId(), c.getClientId(), c.getSourceAmount(),
                c.getSourceCurrency(), c.getTargetAmount(), c.getTargetCurrency(), c.getRate(),
                c.getCreatedAt());
    }
}