package com.personalfinance.service;

import com.personalfinance.domain.model.Category;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * Неизменяемый результат расчётов по категории на момент создания отчёта. Пустые значения лимита и
 * остатка означают отсутствие бюджета.
 */
public final class CategoryReport {
    private final Category category;
    private final BigDecimal totalAmount;
    private final Optional<BigDecimal> budgetLimit;
    private final Optional<BigDecimal> remainingBudget;

    CategoryReport(
            Category category,
            BigDecimal totalAmount,
            Optional<BigDecimal> budgetLimit,
            Optional<BigDecimal> remainingBudget) {
        this.category = category;
        this.totalAmount = totalAmount;
        this.budgetLimit = budgetLimit;
        this.remainingBudget = remainingBudget;
    }

    public Category getCategory() {
        return category;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public Optional<BigDecimal> getBudgetLimit() {
        return budgetLimit;
    }

    public Optional<BigDecimal> getRemainingBudget() {
        return remainingBudget;
    }
}
