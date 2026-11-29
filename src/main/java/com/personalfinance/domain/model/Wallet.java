package com.personalfinance.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class Wallet {
    private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

    private final List<Transaction> transactions = new ArrayList<>();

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
