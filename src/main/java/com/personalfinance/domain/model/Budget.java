package com.personalfinance.domain.model;

import com.personalfinance.util.MoneyUtils;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.UUID;

public final class Budget {
    private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

    private final UUID categoryId;
    private final BigDecimal limit;

    public Budget(Category category, BigDecimal limit) {
        if (category == null) {
            throw new IllegalArgumentException("Категория бюджета не задана.");
        }
        if (category.getType() != CategoryType.EXPENSE) {
            throw new IllegalArgumentException(
                    "Бюджет можно установить только для категории расходов.");
        }

        this.categoryId = category.getId();
        this.limit = MoneyUtils.requireNonNegative(limit);
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public BigDecimal getLimit() {
        return limit;
    }

    /**
     * Рассчитывает расходы категории по всей переданной истории без сохранения промежуточного
     * состояния.
     */
    public BigDecimal calculateSpent(Collection<Transaction> history) {
        if (history == null) {
            throw new IllegalArgumentException("История операций не задана.");
        }

        BigDecimal spent = ZERO_AMOUNT;
        for (Transaction transaction : history) {
            if (transaction == null) {
                throw new IllegalArgumentException("История операций не должна содержать null.");
            }
            if (transaction.getType() == TransactionType.EXPENSE
                    && transaction.getCategoryId().equals(categoryId)) {
                spent = spent.add(transaction.getAmount());
            }
        }
        return spent;
    }

    public BigDecimal calculateRemaining(Collection<Transaction> history) {
        return limit.subtract(calculateSpent(history));
    }
}
