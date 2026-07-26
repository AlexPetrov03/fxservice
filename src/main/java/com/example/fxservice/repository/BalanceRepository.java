package com.example.fxservice.repository;

import com.example.fxservice.domain.Balance;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BalanceRepository extends JpaRepository<Balance, Long> {

    List<Balance> findByClientIdOrderByCurrencyAsc(String clientId);

    Optional<Balance> findByClientIdAndCurrency(String clientId, String currency);

    /**
     * Loads a balance row with a pessimistic write lock so that concurrent
     * conversions for the same client cannot double-spend. The lock is held for
     * the duration of the surrounding transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Balance b where b.clientId = :clientId and b.currency = :currency")
    Optional<Balance> findForUpdate(@Param("clientId") String clientId, @Param("currency") String currency);
}