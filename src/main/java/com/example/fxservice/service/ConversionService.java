package com.example.fxservice.service;

import com.example.fxservice.config.FxProperties;
import com.example.fxservice.domain.Balance;
import com.example.fxservice.domain.Conversion;
import com.example.fxservice.domain.IdempotencyRecord;
import com.example.fxservice.error.BalanceNotFoundException;
import com.example.fxservice.error.ClientNotFoundException;
import com.example.fxservice.error.IdempotencyConflictException;
import com.example.fxservice.error.InsufficientFundsException;
import com.example.fxservice.repository.BalanceRepository;
import com.example.fxservice.repository.ClientRepository;
import com.example.fxservice.repository.ConversionRepository;
import com.example.fxservice.repository.IdempotencyRecordRepository;
import com.example.fxservice.util.MoneyMath;
import com.example.fxservice.web.dto.BalanceView;
import com.example.fxservice.web.dto.ConversionResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Executes currency conversions against per-client balances.
 *
 * <p>Concurrency: Locks balance rows in canonical (sorted) currency order via
 * pessimistic write locks to prevent deadlocks. Debits, credits, and conversion
 * records commit atomically in a single transaction.
 *
 * <p>Idempotency: Caches responses keyed by (clientId, key). Replays return the
 * saved response without re-executing balance changes. The key is re-checked after
 * acquiring locks to handle concurrent initial requests safely.
 */
@Service
public class ConversionService {

    private final ClientRepository clientRepository;
    private final BalanceRepository balanceRepository;
    private final ConversionRepository conversionRepository;
    private final IdempotencyRecordRepository idempotencyRepository;
    private final RateService rateService;
    private final ObjectMapper objectMapper;
    private final int amountScale;
    private final Duration maxRateAge;

    public ConversionService(ClientRepository clientRepository,
                             BalanceRepository balanceRepository,
                             ConversionRepository conversionRepository,
                             IdempotencyRecordRepository idempotencyRepository,
                             RateService rateService,
                             ObjectMapper objectMapper,
                             FxProperties properties) {
        this.clientRepository = clientRepository;
        this.balanceRepository = balanceRepository;
        this.conversionRepository = conversionRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.rateService = rateService;
        this.objectMapper = objectMapper;
        this.amountScale = properties.money().amountScale();
        this.maxRateAge = properties.conversion().maxRateAge();
    }

    @Transactional
    public ConversionResponse convert(String clientId, String sourceCurrency, String targetCurrency,
                                      BigDecimal amount, String idempotencyKey) {
        if (!clientRepository.existsById(clientId)) {
            throw new ClientNotFoundException(clientId);
        }

        BigDecimal sourceAmount = MoneyMath.normalize(amount, amountScale);
        String fingerprint = requestFingerprint(sourceCurrency, targetCurrency, sourceAmount);

        Optional<ConversionResponse> replay = findReplay(clientId, idempotencyKey, fingerprint);
        if (replay.isPresent()) {
            return replay.get();
        }

        // Fetch the rate before locking any balance row, so a slow provider never
        // holds a DB lock. A conversion moves money, so it won't commit on a rate
        // older than fx.conversion.max-rate-age (the read-only /rates path tolerates
        // the full cache TTL); a stale cached quote is refreshed here first.
        RateService.Quote quote = rateService.getRate(sourceCurrency, targetCurrency);
        if (Duration.between(quote.fetchedAt(), Instant.now()).compareTo(maxRateAge) > 0) {
            quote = rateService.refreshRate(sourceCurrency, targetCurrency);
        }
        BigDecimal rate = quote.rate();

        // Lock both balance rows in canonical currency order to avoid deadlocks.
        List<String> lockOrder = Stream.of(sourceCurrency, targetCurrency).sorted().toList();
        Balance first = lockForUpdate(clientId, lockOrder.get(0));
        Balance second = lockForUpdate(clientId, lockOrder.get(1));
        Balance source = source(sourceCurrency, first, second);
        Balance target = source == first ? second : first;

        // Re-check idempotency now that the per-client rows are locked: a concurrent
        // original may have committed while we waited for the lock.
        replay = findReplay(clientId, idempotencyKey, fingerprint);
        if (replay.isPresent()) {
            return replay.get();
        }

        if (source.getAmount().compareTo(sourceAmount) < 0) {
            throw new InsufficientFundsException(clientId, sourceCurrency, source.getAmount(), sourceAmount);
        }

        BigDecimal targetAmount = MoneyMath.convert(sourceAmount, rate, amountScale);
        source.setAmount(source.getAmount().subtract(sourceAmount));
        target.setAmount(target.getAmount().add(targetAmount));

        String transactionId = UUID.randomUUID().toString();
        Instant timestamp = Instant.now();
        conversionRepository.save(new Conversion(transactionId, clientId, sourceCurrency, sourceAmount,
                targetCurrency, targetAmount, rate, timestamp));

        List<BalanceView> balances = currentBalances(clientId);
        ConversionResponse response = new ConversionResponse(transactionId, clientId, sourceAmount,
                sourceCurrency, targetAmount, targetCurrency, rate, timestamp, balances);

        if (idempotencyKey != null) {
            idempotencyRepository.save(new IdempotencyRecord(idempotencyKey, clientId, transactionId,
                    fingerprint, serialize(response), timestamp));
        }

        return response;
    }

    private Optional<ConversionResponse> findReplay(String clientId, String idempotencyKey, String fingerprint) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }

        return idempotencyRepository.findByClientIdAndIdempotencyKey(clientId, idempotencyKey)
                .map(record -> {
                    if (!record.getRequestFingerprint().equals(fingerprint)) {
                        throw new IdempotencyConflictException(idempotencyKey);
                    }
                    return deserialize(record.getResponseBody());
                });
    }

    /**
     * A stable hash of the request payload, used to detect an Idempotency-Key
     * replayed with a different body (currencies or amount).
     */
    static String requestFingerprint(String sourceCurrency, String targetCurrency, BigDecimal amount) {
        String canonical = sourceCurrency + '|' + targetCurrency + '|' + amount.toPlainString();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private Balance lockForUpdate(String clientId, String currency) {
        return balanceRepository.findForUpdate(clientId, currency)
                .orElseThrow(() -> new BalanceNotFoundException(clientId, currency));
    }

    private Balance source(String sourceCurrency, Balance a, Balance b) {
        return a.getCurrency().equals(sourceCurrency) ? a : b;
    }

    private List<BalanceView> currentBalances(String clientId) {
        List<BalanceView> views = new ArrayList<>();
        for (Balance balance : balanceRepository.findByClientIdOrderByCurrencyAsc(clientId)) {
            views.add(new BalanceView(balance.getCurrency(),
                    balance.getAmount().setScale(amountScale, MoneyMath.ROUNDING)));
        }
        return views;
    }

    private String serialize(ConversionResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize conversion response", e);
        }
    }

    private ConversionResponse deserialize(String json) {
        try {
            return objectMapper.readValue(json, ConversionResponse.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize stored conversion response", e);
        }
    }
}