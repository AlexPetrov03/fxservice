package com.example.fxservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Stores the original response for a given (clientId, idempotencyKey) so that a
 * replayed POST /conversions returns the original result without re-applying the
 * balance debit/credit.
 */
@Entity
@Table(name = "idempotency_record", uniqueConstraints = @UniqueConstraint(
        name = "uq_idempotency_client_key", columnNames = {"client_id", "idempotency_key"}
))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class IdempotencyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    @Column(name = "client_id", nullable = false)
    private String clientId;

    @Column(name = "transaction_id", nullable = false)
    private String transactionId;

    @Column(name = "request_fingerprint", nullable = false, length = 64)
    private String requestFingerprint;

    // Small JSON payload stored as plain text.
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "response_body", nullable = false)
    private String responseBody;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public IdempotencyRecord(
            String idempotencyKey,
            String clientId,
            String transactionId,
            String requestFingerprint,
            String responseBody,
            Instant createdAt) {
        this.idempotencyKey = idempotencyKey;
        this.clientId = clientId;
        this.transactionId = transactionId;
        this.requestFingerprint = requestFingerprint;
        this.responseBody = responseBody;
        this.createdAt = createdAt;
    }
}