package com.example.fxservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.fxservice.config.FxProperties;
import com.example.fxservice.domain.Balance;
import com.example.fxservice.domain.Conversion;
import com.example.fxservice.domain.IdempotencyRecord;
import com.example.fxservice.error.BalanceNotFoundException;
import com.example.fxservice.error.ClientNotFoundException;
import com.example.fxservice.error.InsufficientFundsException;
import com.example.fxservice.repository.BalanceRepository;
import com.example.fxservice.repository.ClientRepository;
import com.example.fxservice.repository.ConversionRepository;
import com.example.fxservice.repository.IdempotencyRecordRepository;
import com.example.fxservice.web.dto.ConversionResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConversionServiceTest {

    private static final String CLIENT = "CLIENT-001";

    @Mock
    private ClientRepository clientRepository;
    @Mock
    private BalanceRepository balanceRepository;
    @Mock
    private ConversionRepository conversionRepository;
    @Mock
    private IdempotencyRecordRepository idempotencyRepository;
    @Mock
    private RateService rateService;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    private ConversionService service;

    @BeforeEach
    void setUp() {
        FxProperties properties = new FxProperties(
                new FxProperties.Provider("http://localhost", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new FxProperties.Cache(Duration.ofMinutes(1), 100L),
                new FxProperties.Money(2, 8),
                new FxProperties.Conversion(Duration.ofSeconds(60)));
        service = new ConversionService(clientRepository, balanceRepository, conversionRepository,
                idempotencyRepository, rateService, objectMapper, properties);
    }

    @Test
    void happyPathDebitsSourceAndCreditsTarget() {
        Balance usd = new Balance(CLIENT, "USD", new BigDecimal("10000.0000"));
        Balance eur = new Balance(CLIENT, "EUR", new BigDecimal("8000.0000"));
        when(clientRepository.existsById(CLIENT)).thenReturn(true);
        when(rateService.getRate("USD", "EUR"))
                .thenReturn(new RateService.Quote(new BigDecimal("0.90"), Instant.now()));
        when(balanceRepository.findForUpdate(CLIENT, "USD")).thenReturn(Optional.of(usd));
        when(balanceRepository.findForUpdate(CLIENT, "EUR")).thenReturn(Optional.of(eur));
        when(balanceRepository.findByClientIdOrderByCurrencyAsc(CLIENT)).thenReturn(List.of(eur, usd));

        ConversionResponse response =
                service.convert(CLIENT, "USD", "EUR", new BigDecimal("100.00"), null);

        assertThat(usd.getAmount()).isEqualByComparingTo("9900.00");
        assertThat(eur.getAmount()).isEqualByComparingTo("8090.00");
        assertThat(response.targetAmount()).isEqualByComparingTo("90.00");
        assertThat(response.sourceAmount()).isEqualByComparingTo("100.00");
        assertThat(response.transactionId()).isNotBlank();

        ArgumentCaptor<Conversion> captor = ArgumentCaptor.forClass(Conversion.class);
        verify(conversionRepository).save(captor.capture());
        assertThat(captor.getValue().getTargetAmount()).isEqualByComparingTo("90.00");
    }

    @Test
    void insufficientFundsThrowsAndPersistsNothing() {
        Balance usd = new Balance(CLIENT, "USD", new BigDecimal("50.0000"));
        Balance eur = new Balance(CLIENT, "EUR", new BigDecimal("8000.0000"));
        when(clientRepository.existsById(CLIENT)).thenReturn(true);
        when(rateService.getRate("USD", "EUR"))
                .thenReturn(new RateService.Quote(new BigDecimal("0.90"), Instant.now()));
        when(balanceRepository.findForUpdate(CLIENT, "USD")).thenReturn(Optional.of(usd));
        when(balanceRepository.findForUpdate(CLIENT, "EUR")).thenReturn(Optional.of(eur));

        assertThatThrownBy(() -> service.convert(CLIENT, "USD", "EUR", new BigDecimal("100.00"), null))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(usd.getAmount()).isEqualByComparingTo("50.0000");
        verify(conversionRepository, never()).save(any());
    }

    @Test
    void idempotentReplayReturnsStoredResultWithoutConverting() throws Exception {
        ConversionResponse original = new ConversionResponse("tx-1", CLIENT, new BigDecimal("100.00"),
                "USD", new BigDecimal("90.00"), "EUR", new BigDecimal("0.90"), Instant.now(), List.of());
        String fingerprint = ConversionService.requestFingerprint("USD", "EUR", new BigDecimal("100.00"));
        IdempotencyRecord record = new IdempotencyRecord("key-1", CLIENT, "tx-1",
                fingerprint, objectMapper.writeValueAsString(original), Instant.now());
        when(clientRepository.existsById(CLIENT)).thenReturn(true);
        when(idempotencyRepository.findByClientIdAndIdempotencyKey(CLIENT, "key-1"))
                .thenReturn(Optional.of(record));

        ConversionResponse response =
                service.convert(CLIENT, "USD", "EUR", new BigDecimal("100.00"), "key-1");

        assertThat(response.transactionId()).isEqualTo("tx-1");
        verify(balanceRepository, never()).findForUpdate(eq(CLIENT), any());
        verify(conversionRepository, never()).save(any());
    }

    @Test
    void unknownClientThrows() {
        when(clientRepository.existsById("NOPE")).thenReturn(false);

        assertThatThrownBy(() -> service.convert("NOPE", "USD", "EUR", new BigDecimal("10"), null))
                .isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void missingSourceBalanceThrows() {
        Balance eur = new Balance(CLIENT, "EUR", new BigDecimal("8000.0000"));
        when(clientRepository.existsById(CLIENT)).thenReturn(true);
        when(rateService.getRate("USD", "EUR"))
                .thenReturn(new RateService.Quote(new BigDecimal("0.90"), Instant.now()));
        when(balanceRepository.findForUpdate(CLIENT, "EUR")).thenReturn(Optional.of(eur));
        when(balanceRepository.findForUpdate(CLIENT, "USD")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.convert(CLIENT, "USD", "EUR", new BigDecimal("10"), null))
                .isInstanceOf(BalanceNotFoundException.class);
    }

    @Test
    void staleCachedRateIsRefreshedBeforeConverting() {
        Balance usd = new Balance(CLIENT, "USD", new BigDecimal("10000.0000"));
        Balance eur = new Balance(CLIENT, "EUR", new BigDecimal("8000.0000"));
        when(clientRepository.existsById(CLIENT)).thenReturn(true);
        // Cached quote is 2 minutes old, past the 60s conversion freshness bound.
        when(rateService.getRate("USD", "EUR"))
                .thenReturn(new RateService.Quote(new BigDecimal("0.80"), Instant.now().minusSeconds(120)));
        when(rateService.refreshRate("USD", "EUR"))
                .thenReturn(new RateService.Quote(new BigDecimal("0.90"), Instant.now()));
        when(balanceRepository.findForUpdate(CLIENT, "USD")).thenReturn(Optional.of(usd));
        when(balanceRepository.findForUpdate(CLIENT, "EUR")).thenReturn(Optional.of(eur));
        when(balanceRepository.findByClientIdOrderByCurrencyAsc(CLIENT)).thenReturn(List.of(eur, usd));

        ConversionResponse response =
                service.convert(CLIENT, "USD", "EUR", new BigDecimal("100.00"), null);

        verify(rateService).refreshRate("USD", "EUR");
        // The refreshed 0.90 rate is used, not the stale 0.80.
        assertThat(response.rate()).isEqualByComparingTo("0.90");
        assertThat(response.targetAmount()).isEqualByComparingTo("90.00");
    }

    @Test
    void freshCachedRateIsUsedWithoutRefreshing() {
        Balance usd = new Balance(CLIENT, "USD", new BigDecimal("10000.0000"));
        Balance eur = new Balance(CLIENT, "EUR", new BigDecimal("8000.0000"));
        when(clientRepository.existsById(CLIENT)).thenReturn(true);
        // Cached quote is well within the 60s bound.
        when(rateService.getRate("USD", "EUR"))
                .thenReturn(new RateService.Quote(new BigDecimal("0.90"), Instant.now().minusSeconds(5)));
        when(balanceRepository.findForUpdate(CLIENT, "USD")).thenReturn(Optional.of(usd));
        when(balanceRepository.findForUpdate(CLIENT, "EUR")).thenReturn(Optional.of(eur));
        when(balanceRepository.findByClientIdOrderByCurrencyAsc(CLIENT)).thenReturn(List.of(eur, usd));

        ConversionResponse response =
                service.convert(CLIENT, "USD", "EUR", new BigDecimal("100.00"), null);

        verify(rateService, never()).refreshRate(any(), any());
        assertThat(response.rate()).isEqualByComparingTo("0.90");
    }
}