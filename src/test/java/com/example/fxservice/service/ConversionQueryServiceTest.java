package com.example.fxservice.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.fxservice.domain.Conversion;
import com.example.fxservice.repository.ConversionRepository;
import com.example.fxservice.web.dto.ConversionSummary;
import com.example.fxservice.web.dto.PageResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/**
 * Exercises the JPA specification filtering used by conversion history, with
 * particular attention to the UTC calendar-day boundary where off-by-one bugs
 * tend to hide.
 */
@DataJpaTest
class ConversionQueryServiceTest {

    @Autowired
    private ConversionRepository conversionRepository;

    private ConversionQueryService service;

    private final Pageable pageable = PageRequest.of(0, 20);

    @BeforeEach
    void setUp() {
        service = new ConversionQueryService(conversionRepository);
    }

    private Conversion conversion(String transactionId, String clientId, Instant createdAt) {
        return new Conversion(transactionId, clientId, "USD", new BigDecimal("100.0000"),
                "EUR", new BigDecimal("90.0000"), new BigDecimal("0.90000000"), createdAt);
    }

    @Test
    void filtersByTransactionId() {
        conversionRepository.save(conversion("tx-1", "CLIENT-001", Instant.parse("2026-01-15T10:00:00Z")));
        conversionRepository.save(conversion("tx-2", "CLIENT-001", Instant.parse("2026-01-15T11:00:00Z")));

        PageResponse<ConversionSummary> result = service.search("tx-1", null, null, pageable);

        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.content()).extracting(ConversionSummary::transactionId).containsExactly("tx-1");
    }

    @Test
    void filtersByClientId() {
        conversionRepository.save(conversion("tx-1", "CLIENT-001", Instant.parse("2026-01-15T10:00:00Z")));
        conversionRepository.save(conversion("tx-2", "CLIENT-002", Instant.parse("2026-01-15T10:00:00Z")));

        PageResponse<ConversionSummary> result = service.search(null, null, "CLIENT-002", pageable);

        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.content()).extracting(ConversionSummary::transactionId).containsExactly("tx-2");
    }

    @Test
    void dateFilterIncludesStartOfDayAndExcludesNextDay() {
        LocalDate day = LocalDate.of(2026, 1, 15);
        Instant startOfDay = day.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant nextDayStart = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        conversionRepository.save(conversion("tx-prev", "CLIENT-001", startOfDay.minusSeconds(1)));
        conversionRepository.save(conversion("tx-start", "CLIENT-001", startOfDay));
        conversionRepository.save(conversion("tx-late", "CLIENT-001", nextDayStart.minusSeconds(1)));
        conversionRepository.save(conversion("tx-next", "CLIENT-001", nextDayStart));

        PageResponse<ConversionSummary> result = service.search(null, day, null, pageable);

        assertThat(result.content()).extracting(ConversionSummary::transactionId)
                .containsExactlyInAnyOrder("tx-start", "tx-late");
    }
}