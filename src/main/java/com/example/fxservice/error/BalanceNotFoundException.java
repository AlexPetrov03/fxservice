package com.example.fxservice.error;

public class BalanceNotFoundException extends RuntimeException{
    public BalanceNotFoundException(String clientId, String currency){
        super("Client %s holds no %s balance".formatted(clientId, currency));
    }
}
