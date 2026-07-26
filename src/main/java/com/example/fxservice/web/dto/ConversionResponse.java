package com.example.fxservice.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(description = "Result of a currency conversion, including the client's updated balances")
public record ConversionResponse(
        String transactionId,
        String clientId,
        BigDecimal sourceAmount,
        String sourceCurrency,
        BigDecimal targetAmount,
        String targetCurrency,
        BigDecimal rate,
        Instant timestamp,
        List<BalanceView> balances) {
}