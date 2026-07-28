package com.example.fxservice.service;

import com.example.fxservice.config.CacheConfig;
import com.example.fxservice.config.FxProperties;
import com.example.fxservice.provider.FxRateProvider;
import com.example.fxservice.util.MoneyMath;
import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Provides exchange rates cached per currency pair (see {@link CacheConfig}).
 * Normalizes rates to the configured scale and caches the fetch timestamp
 * to track quote freshness accurately.
 */
@Service
public class RateService {

    private final FxRateProvider rateProvider;
    private final int rateScale;

    public RateService(FxRateProvider rateProvider, FxProperties properties) {
        this.rateProvider = rateProvider;
        this.rateScale = properties.money().rateScale();
    }

    @Cacheable(cacheNames = CacheConfig.RATES_CACHE, key = "#from + '->' + #to")
    public Quote getRate(String from, String to) {
        return fetch(from, to);
    }

    /**
     * Fetches a fresh quote from the provider and replaces the cached entry,
     * regardless of whether an entry already exists. Used by the conversion
     * path to bound rate age below the cache TTL.
     */
    @CachePut(cacheNames = CacheConfig.RATES_CACHE, key = "#from + '->' + #to")
    public Quote refreshRate(String from, String to) {
        return fetch(from, to);
    }

    private Quote fetch(String from, String to){
        BigDecimal rate = MoneyMath.normalize(rateProvider.getRate(from, to), rateScale);
        return new Quote(rate, Instant.now());
    }

    /**
     * An exchange rate paired with its original fetch timestamp.
     */
    public record Quote(BigDecimal rate, Instant fetchedAt) {
    }
}