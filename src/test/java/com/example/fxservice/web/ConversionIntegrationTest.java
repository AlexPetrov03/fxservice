package com.example.fxservice.web;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.fxservice.provider.FxRateProvider;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * End-to-end test: controllers through the full Spring context against a real
 * PostgreSQL database (Testcontainers), with Liquibase applying the production
 * migrations and seed data. Validates the schema, dialect, and {@code SELECT ... FOR
 * UPDATE} locking on the production engine. Only the FX provider is mocked, for
 * determinism; each test rolls back to restore seeded balances. Requires Docker.
 */
@SpringBootTest
@Testcontainers
@Transactional
class ConversionIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    @MockitoBean
    private FxRateProvider rateProvider;

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        lenient().when(rateProvider.getRate(any(), any())).thenReturn(new BigDecimal("0.90"));
    }

    @Test
    void happyPathConvertsAndUpdatesBalances() throws Exception {
        mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "CLIENT-001")
                        .contentType("application/json")
                        .content("{\"sourceCurrency\":\"USD\",\"targetCurrency\":\"EUR\",\"amount\":100.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceAmount").value(100.00))
                .andExpect(jsonPath("$.targetAmount").value(90.00))
                .andExpect(jsonPath("$.rate").value(0.90))
                .andExpect(jsonPath("$.balances[?(@.currency=='USD')].amount", contains(9900.00)))
                .andExpect(jsonPath("$.balances[?(@.currency=='EUR')].amount", contains(8090.00)));

        mockMvc.perform(get("/clients/CLIENT-001/balances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.currency=='USD')].amount", contains(9900.00)));
    }

    @Test
    void idempotentReplayReturnsSameResultWithoutDoubleDebit() throws Exception {
        String body = "{\"sourceCurrency\":\"USD\",\"targetCurrency\":\"EUR\",\"amount\":100.00}";

        String first = mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "CLIENT-001")
                        .header("Idempotency-Key", "key-1")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String second = mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "CLIENT-001")
                        .header("Idempotency-Key", "key-1")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(second).isEqualTo(first);

        // Only one debit applied.
        mockMvc.perform(get("/clients/CLIENT-001/balances"))
                .andExpect(jsonPath("$[?(@.currency=='USD')].amount", contains(9900.00)));

        // Exactly one conversion persisted.
        mockMvc.perform(get("/conversions").param("clientId", "CLIENT-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void replayWithDifferentPayloadReturns409() throws Exception {
        mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "CLIENT-001")
                        .header("Idempotency-Key", "key-conflict")
                        .contentType("application/json")
                        .content("{\"sourceCurrency\":\"USD\",\"targetCurrency\":\"EUR\",\"amount\":100.00}"))
                .andExpect(status().isOk());

        // Same key, different amount -> conflict, and no second debit.
        mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "CLIENT-001")
                        .header("Idempotency-Key", "key-conflict")
                        .contentType("application/json")
                        .content("{\"sourceCurrency\":\"USD\",\"targetCurrency\":\"EUR\",\"amount\":5000.00}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        mockMvc.perform(get("/clients/CLIENT-001/balances"))
                .andExpect(jsonPath("$[?(@.currency=='USD')].amount", contains(9900.00)));
    }

    @Test
    void insufficientFundsReturns422() throws Exception {
        mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "CLIENT-001")
                        .contentType("application/json")
                        .content("{\"sourceCurrency\":\"USD\",\"targetCurrency\":\"EUR\",\"amount\":999999.00}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void unknownClientReturns404() throws Exception {
        mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "NOPE")
                        .contentType("application/json")
                        .content("{\"sourceCurrency\":\"USD\",\"targetCurrency\":\"EUR\",\"amount\":10.00}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_FOUND"));
    }

    @Test
    void missingCurrencyBalanceReturns404() throws Exception {
        // CLIENT-002 holds only GBP.
        mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "CLIENT-002")
                        .contentType("application/json")
                        .content("{\"sourceCurrency\":\"USD\",\"targetCurrency\":\"EUR\",\"amount\":10.00}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BALANCE_NOT_FOUND"));
    }

    @Test
    void negativeAmountReturns400() throws Exception {
        mockMvc.perform(post("/conversions")
                        .header("X-Client-Id", "CLIENT-001")
                        .contentType("application/json")
                        .content("{\"sourceCurrency\":\"USD\",\"targetCurrency\":\"EUR\",\"amount\":-5.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void historyRequiresAtLeastOneFilter() throws Exception {
        mockMvc.perform(get("/conversions"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void ratesEndpointReturnsRate() throws Exception {
        mockMvc.perform(get("/rates").param("from", "USD").param("to", "EUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("USD"))
                .andExpect(jsonPath("$.to").value("EUR"))
                .andExpect(jsonPath("$.rate").value(0.90));
    }
}