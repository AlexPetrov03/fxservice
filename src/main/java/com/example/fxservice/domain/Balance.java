package com.example.fxservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A single client-and-currency balance row. There is at most one row per
 * (clientId, currency) pair, enforced by a unique constraint.
 */
@Entity
@Table(name = "balance", uniqueConstraints = @UniqueConstraint(
        name = "uq_balance_client_currency", columnNames = {"client_id", "currency"}
))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Balance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "client_id", nullable = false)
    private String clientId;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Setter
    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    // Custom constructor if you want to instantiate without passing 'id'
    public Balance(String clientId, String currency, BigDecimal amount) {
        this.clientId = clientId;
        this.currency = currency;
        this.amount = amount;
    }
}