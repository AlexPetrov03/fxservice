package com.example.fxservice.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Centralised money arithmetic. ALL amounts use a fixed scale and
 * {@link RoundingMode#HALF_EVEN} (banker's rounding) to keep results
 * deterministic and unbiased. Never use {@code double}/{@code float} for money.
 */
public final class MoneyMath {

    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    private MoneyMath() {
    }

    /**
     * Converts {@code amount} using {@code rate}, rounding the result to
     * {@code scale} decimal places.
     */
    public static BigDecimal convert(BigDecimal amount, BigDecimal rate, int scale) {
        return amount.multiply(rate).setScale(scale, ROUNDING);
    }

    /**
     * Normalises an amount to the given scale (no information is lost when the
     * input has been validated to carry at most {@code scale} fraction digits).
     */
    public static BigDecimal normalize(BigDecimal amount, int scale) {
        return amount.setScale(scale, ROUNDING);
    }
}