package com.example.fxservice.error;

public class ClientNotFoundException extends RuntimeException{
    public ClientNotFoundException(String clientId){
        super("Client %s not found".formatted(clientId));
    }
}
