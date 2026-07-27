package com.example.fxservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.fxservice.config.CacheConfig;
import com.example.fxservice.provider.FxRateProvider;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Verifies that {@link RateService} caches provider responses per currency pair,
 * so repeated lookups for the same pair hit the provider only once while distinct
 * pairs are fetched independently.
 */
@SpringBootTest
class RateServiceCacheTest {

    @MockitoBean
    private FxRateProvider rateProvider;

    @Autowired
    private RateService rateService;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void clearCache() {
        cacheManager.getCache(CacheConfig.RATES_CACHE).clear();
    }

    @Test
    void repeatedLookupForSamePairHitsProviderOnce() {
        when(rateProvider.getRate("USD", "EUR")).thenReturn(new BigDecimal("0.90"));

        rateService.getRate("USD", "EUR");
        rateService.getRate("USD", "EUR");

        verify(rateProvider, times(1)).getRate("USD", "EUR");
    }

    @Test
    void distinctPairsAreCachedIndependently() {
        when(rateProvider.getRate(any(), any())).thenReturn(new BigDecimal("0.90"));

        rateService.getRate("USD", "EUR");
        rateService.getRate("USD", "GBP");
        rateService.getRate("USD", "EUR");

        verify(rateProvider, times(1)).getRate("USD", "EUR");
        verify(rateProvider, times(1)).getRate("USD", "GBP");
    }
}