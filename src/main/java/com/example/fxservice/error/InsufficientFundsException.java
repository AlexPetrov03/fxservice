package com.example.fxservice.error;

import java.math.BigDecimal;

public class InsufficientFundsException extends RuntimeException{
    public InsufficientFundsException(String clientId, String currency,
                                      BigDecimal available, BigDecimal requested){
        super("Client %s has insufficient %s funds: available %s, requested %s"
                .formatted(clientId, currency, available, requested));
    }
}
