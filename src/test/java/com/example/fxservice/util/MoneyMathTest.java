package com.example.fxservice.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyMathTest {

    @Test
    void convertRoundsHalfEven() {
        // 100 * 0.87658 = 87.658 -> 87.66 (round half up at the boundary is not hit here)
        assertThat(MoneyMath.convert(new BigDecimal("100.00"), new BigDecimal("0.87658"), 2))
                .isEqualByComparingTo("87.66");
    }

    @Test
    void convertUsesBankersRoundingOnExactHalf() {
        // 2.5 at scale 0 -> 2 (half-even rounds to nearest even)
        assertThat(MoneyMath.convert(new BigDecimal("5"), new BigDecimal("0.5"), 0))
                .isEqualByComparingTo("2");
        // 3.5 at scale 0 -> 4
        assertThat(MoneyMath.convert(new BigDecimal("7"), new BigDecimal("0.5"), 0))
                .isEqualByComparingTo("4");
    }

    @Test
    void normalizeSetsScale() {
        assertThat(MoneyMath.normalize(new BigDecimal("10"), 2).scale()).isEqualTo(2);
    }
}