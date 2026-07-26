package com.example.fxservice.provider;

import java.math.BigDecimal;
import java.util.Map;

import com.example.fxservice.error.CurrencyNotSupportedException;
import com.example.fxservice.error.RateProviderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * {@link FxRateProvider} backed by the Frankfurter API
 * (https://frankfurter.dev). Example:
 * {@code GET /latest?base=USD&symbols=EUR -> }
 * {@code {"amount":1.0, "base":"USD", "date":"2026-07-22", "rates":{"EUR":0.87658}}}.
 */
@Component
public class FrankfurterRateProvider implements FxRateProvider {

    private static final Logger log = LoggerFactory.getLogger(FrankfurterRateProvider.class);

    private final RestClient restClient;

    public FrankfurterRateProvider(RestClient fxRestClient) {
        this.restClient = fxRestClient;
    }

    @Override
    public BigDecimal getRate(String from, String to) {
        if (from.equals(to)) {
            return BigDecimal.ONE;
        }

        FrankfurterResponse response;
        try {
            response = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/latest")
                            .queryParam("base", from)
                            .queryParam("symbols", to)
                            .build())
                    .retrieve()
                    .body(FrankfurterResponse.class);
        } catch (HttpClientErrorException e) {
            HttpStatusCode status = e.getStatusCode();
            // Only responses that genuinely reject the currency pair map to an
            // unsupported-pair error. Frankfurter answers 404 for an unknown code
            // and 422 for a malformed symbol.
            if (status.isSameCodeAs(HttpStatus.NOT_FOUND)
                    || status.isSameCodeAs(HttpStatus.UNPROCESSABLE_ENTITY)) {
                throw new CurrencyNotSupportedException(from, to);
            }
            // 401/403 policy blocks, 429 throttling and other 4xx are provider-side
            // failures, not a problem with the caller's currency pair.
            log.warn("FX provider returned {} for {}->{}", status, from, to);
            throw new RateProviderException("FX rate provider request failed with status " + status, e);
        } catch (RestClientException e) {
            // Timeouts, connection failures, 5xx, malformed body.
            log.warn("FX provider call failed for {}->{}: {}", from, to, e.getMessage());
            throw new RateProviderException("FX rate provider is unavailable", e);
        }

        if (response == null || response.rates() == null || response.rates().get(to) == null) {
            throw new CurrencyNotSupportedException(from, to);
        }

        return response.rates().get(to);
    }

    /**
     * Minimal projection of the Frankfurter response. Rates are bound as
     * {@link BigDecimal} to preserve exact decimal precision.
     */
    record FrankfurterResponse(String base, String date, Map<String, BigDecimal> rates) {
    }
}