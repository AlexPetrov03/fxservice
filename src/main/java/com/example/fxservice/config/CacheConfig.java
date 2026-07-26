package com.example.fxservice.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Enables caching and configures a Caffeine-backed cache for FX rates with a
 * time-based TTL. Rates are refreshed lazily after the TTL expires, which bounds
 * the staleness of quoted rates without adding an eviction scheduler.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String RATES_CACHE = "rates";

    @Bean
    public CacheManager cacheManager(FxProperties properties) {
        FxProperties.Cache cache = properties.cache();
        CaffeineCacheManager cacheManager = new CaffeineCacheManager(RATES_CACHE);
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(cache.ttl())
                .maximumSize(cache.maxSize()));
        return cacheManager;
    }
}