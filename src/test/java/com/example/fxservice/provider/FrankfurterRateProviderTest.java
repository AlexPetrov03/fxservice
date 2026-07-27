package com.example.fxservice.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;

import com.example.fxservice.error.CurrencyNotSupportedException;
import com.example.fxservice.error.RateProviderException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Exercises the real {@link FrankfurterRateProvider} against a stubbed HTTP
 * transport ({@link MockRestServiceServer}) so its URL building, JSON parsing,
 * and status-to-exception mapping run for real without touching the network.
 */
class FrankfurterRateProviderTest {

    private RestClient.Builder builder;
    private MockRestServiceServer server;
    private FrankfurterRateProvider provider;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder().baseUrl("http://localhost");
        server = MockRestServiceServer.bindTo(builder).build();
        provider = new FrankfurterRateProvider(builder.build());
    }

    @Test
    void parsesRateFromSuccessfulResponse() {
        server.expect(requestTo("http://localhost/latest?base=USD&symbols=EUR"))
                .andRespond(withSuccess(
                        "{\"amount\":1.0,\"base\":\"USD\",\"date\":\"2026-07-22\",\"rates\":{\"EUR\":0.87658}}",
                        MediaType.APPLICATION_JSON));

        BigDecimal rate = provider.getRate("USD", "EUR");

        assertThat(rate).isEqualByComparingTo("0.87658");
        server.verify();
    }

    @Test
    void sameCurrencyShortCircuitsWithoutHttpCall() {
        // No server expectation set: any HTTP call would fail verification.
        assertThat(provider.getRate("USD", "USD")).isEqualByComparingTo("1");
        server.verify();
    }

    @Test
    void notFoundMapsToCurrencyNotSupported() {
        server.expect(requestTo("http://localhost/latest?base=USD&symbols=EUR"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> provider.getRate("USD", "EUR"))
                .isInstanceOf(CurrencyNotSupportedException.class);
    }

    @Test
    void unprocessableEntityMapsToCurrencyNotSupported() {
        server.expect(requestTo("http://localhost/latest?base=USD&symbols=EUR"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY));

        assertThatThrownBy(() -> provider.getRate("USD", "EUR"))
                .isInstanceOf(CurrencyNotSupportedException.class);
    }

    @Test
    void serverErrorMapsToRateProviderException() {
        server.expect(requestTo("http://localhost/latest?base=USD&symbols=EUR"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> provider.getRate("USD", "EUR"))
                .isInstanceOf(RateProviderException.class);
    }

    @Test
    void malformedBodyMapsToRateProviderException() {
        server.expect(requestTo("http://localhost/latest?base=USD&symbols=EUR"))
                .andRespond(withSuccess("{ not valid json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.getRate("USD", "EUR"))
                .isInstanceOf(RateProviderException.class);
    }

    @Test
    void missingTargetRateMapsToCurrencyNotSupported() {
        server.expect(requestTo("http://localhost/latest?base=USD&symbols=EUR"))
                .andRespond(withSuccess(
                        "{\"amount\":1.0,\"base\":\"USD\",\"date\":\"2026-07-22\",\"rates\":{}}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.getRate("USD", "EUR"))
                .isInstanceOf(CurrencyNotSupportedException.class);
    }
}