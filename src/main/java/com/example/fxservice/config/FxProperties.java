package com.example.fxservice.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly-typed configuration for the FX service, bound from the {@code fx.*}
 * namespace in application.yml.
 */
@ConfigurationProperties(prefix = "fx")
public record FxProperties(Provider provider, Cache cache, Money money) {

    public record Provider(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    }

    public record Cache(Duration ttl, Long maxSize) {
    }

    public record Money(int amountScale, int rateScale) {
    }
}