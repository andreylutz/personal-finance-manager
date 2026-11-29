package com.personalfinance.util;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyUtilsTest {
    @ParameterizedTest
    @CsvSource({"10, 10.00", "10.5, 10.50", "0.01, 0.01", "12.340, 12.34"})
    void parsesPositiveAmountsWithTwoDecimalPlaces(String input, String expected) {
        BigDecimal amount = MoneyUtils.parsePositive(input);
        assertEquals(0, new BigDecimal(expected).compareTo(amount));
        assertEquals(2, amount.scale());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "abc", "12,34", "0", "-1", "12.345"})
    void rejectsInvalidPositiveInput(String input) {
        assertThrows(IllegalArgumentException.class, () -> MoneyUtils.parsePositive(input));
    }

    @ParameterizedTest
    @CsvSource({"0, 0.00", "12.3, 12.30"})
    void parsesNonNegativeAmountsIncludingZero(String input, String expected) {
        BigDecimal amount = MoneyUtils.parseNonNegative(input);
        assertEquals(0, new BigDecimal(expected).compareTo(amount));
        assertEquals(2, amount.scale());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-1", "0.001"})
    void rejectsInvalidNonNegativeInput(String input) {
        assertThrows(IllegalArgumentException.class, () -> MoneyUtils.parseNonNegative(input));
    }

    @ParameterizedTest
    @CsvSource({"0, 0.00", "-12.3, -12.30", "1E+3, 1000.00"})
    void formatsAmountsAsPlainDecimals(String input, String expected) {
        assertEquals(expected, MoneyUtils.format(new BigDecimal(input)));
    }

    @Test
    void validatesAmountsPassedDirectlyAsBigDecimal() {
        assertThrows(IllegalArgumentException.class, () -> MoneyUtils.requirePositive(null));
        assertThrows(
                IllegalArgumentException.class, () -> MoneyUtils.requirePositive(BigDecimal.ZERO));
        assertEquals(2, MoneyUtils.requirePositive(new BigDecimal("1")).scale());
    }

    @Test
    void rejectsMissingNonNegativeAmount() {
        assertThrows(IllegalArgumentException.class, () -> MoneyUtils.requireNonNegative(null));
    }

    @Test
    void rejectsInvalidFormattingInsteadOfRounding() {
        assertThrows(IllegalArgumentException.class, () -> MoneyUtils.format(null));
        assertThrows(
                IllegalArgumentException.class, () -> MoneyUtils.format(new BigDecimal("0.001")));
    }
}
