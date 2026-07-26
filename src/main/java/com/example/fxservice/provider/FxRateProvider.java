package com.example.fxservice.provider;

import com.example.fxservice.error.CurrencyNotSupportedException;
import com.example.fxservice.error.RateProviderException;

import java.math.BigDecimal;

/**
 * Abstraction over an external foreign-exchange rate source.
 */
public interface FxRateProvider {

    /**
     * Returns the exchange rate to convert one unit of {@code from} into
     * {@code to}. Returns {@link BigDecimal#ONE} when the currencies are equal.
     *
     * @throws CurrencyNotSupportedException if the provider does not quote the pair
     * @throws RateProviderException         if the provider is unavailable or errors
     */
    BigDecimal getRate(String from, String to);
}