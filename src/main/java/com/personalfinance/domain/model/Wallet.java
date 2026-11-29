package com.personalfinance.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class Wallet {
    private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

    private final List<Transaction> transactions = new ArrayList<>();
    private final Map<UUID, Budget> budgets = new HashMap<>();

    public void addTransaction(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Операция не задана.");
        }

        for (Transaction existingTransaction : transactions) {
            if (existingTransaction.getId().equals(transaction.getId())) {
                throw new IllegalArgumentException("Операция с таким идентификатором уже существует.");
            }
        }

        transactions.add(transaction);
    }

    /**
     * Возвращает неизменяемый снимок истории в порядке добавления операций.
     */
    public List<Transaction> getHistory() {
        return List.copyOf(transactions);
    }

    public void setBudget(Budget budget) {
        if (budget == null) {
            throw new IllegalArgumentException("Бюджет не задан.");
        }
        budgets.put(budget.getCategoryId(), budget);
    }

    /**
     * Пустой Optional означает отсутствие бюджета; установленный нулевой лимит возвращается как бюджет.
     */
    public Optional<Budget> getBudget(UUID categoryId) {
        if (categoryId == null) {
            throw new IllegalArgumentException("Идентификатор категории не задан.");
        }
        return Optional.ofNullable(budgets.get(categoryId));
    }

    public BigDecimal getTotalIncome() {
        return calculateTotal(TransactionType.INCOME);
    }

    public BigDecimal getTotalExpenses() {
        return calculateTotal(TransactionType.EXPENSE);
    }

    public BigDecimal getBalance() {
        return getTotalIncome().subtract(getTotalExpenses());
    }

    private BigDecimal calculateTotal(TransactionType type) {
        BigDecimal total = ZERO_AMOUNT;
        for (Transaction transaction : transactions) {
            if (transaction.getType() == type) {
                total = total.add(transaction.getAmount());
            }
        }
        return total;
    }
}
