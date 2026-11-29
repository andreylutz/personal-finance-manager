package com.personalfinance.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyUtils {
    private static final int SCALE = 2;

    private MoneyUtils() {}

    public static BigDecimal parsePositive(String input) {
        return requirePositive(parseAmount(input));
    }

    public static BigDecimal parseNonNegative(String input) {
        return requireNonNegative(parseAmount(input));
    }

    public static BigDecimal requirePositive(BigDecimal amount) {
        BigDecimal normalizedAmount = normalize(amount);
        if (normalizedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Сумма должна быть больше нуля.");
        }
        return normalizedAmount;
    }

    public static BigDecimal requireNonNegative(BigDecimal amount) {
        BigDecimal normalizedAmount = normalize(amount);
        if (normalizedAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Сумма не должна быть отрицательной.");
        }
        return normalizedAmount;
    }

    public static String format(BigDecimal amount) {
        return normalize(amount).toPlainString();
    }

    private static BigDecimal parseAmount(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("Сумма не должна быть пустой.");
        }
        try {
            return new BigDecimal(input.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "Введите число с точкой в качестве разделителя, например 123.45.", exception);
        }
    }

    private static BigDecimal normalize(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("Сумма не задана.");
        }

        try {
            return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(
                    "Сумма должна быть представлена с двумя знаками после точки без округления.",
                    exception);
        }
    }
}
