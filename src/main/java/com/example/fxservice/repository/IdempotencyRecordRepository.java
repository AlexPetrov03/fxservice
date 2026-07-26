package com.example.fxservice.repository;

import com.example.fxservice.domain.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, Long> {
    Optional<IdempotencyRecord> findByClientIdAndIdempotencyKey(String clientId, String idempotencyKey);
}
