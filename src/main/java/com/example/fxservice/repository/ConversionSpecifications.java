package com.example.fxservice.repository;

import com.example.fxservice.domain.Conversion;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * Builds JPA specifications for filtering conversion history by any combination
 * of transactionId, calendar date (UTC), and clientId.
 */
public final class ConversionSpecifications {

    private ConversionSpecifications() {
    }

    public static Specification<Conversion> byFilters(String transactionId, LocalDate date, String clientId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (transactionId != null) {
                predicates.add(cb.equal(root.get("transactionId"), transactionId));
            }
            if (clientId != null) {
                predicates.add(cb.equal(root.get("clientId"), clientId));
            }
            if (date != null) {
                Instant start = date.atStartOfDay(ZoneOffset.UTC).toInstant();
                Instant end = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), start));
                predicates.add(cb.lessThan(root.get("createdAt"), end));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}