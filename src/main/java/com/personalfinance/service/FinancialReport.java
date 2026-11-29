package com.personalfinance.service;

import java.math.BigDecimal;
import java.util.List;

/** Снимок общих итогов и категорий. Последующие изменения кошелька не меняют этот отчёт. */
public final class FinancialReport {
    private final BigDecimal totalIncome;
    private final BigDecimal totalExpenses;
    private final BigDecimal balance;
    private final List<CategoryReport> incomeByCategory;
    private final List<CategoryReport> expensesByCategory;

    FinancialReport(
            BigDecimal totalIncome,
            BigDecimal totalExpenses,
            BigDecimal balance,
            List<CategoryReport> incomeByCategory,
            List<CategoryReport> expensesByCategory) {
        this.totalIncome = totalIncome;
        this.totalExpenses = totalExpenses;
        this.balance = balance;
        this.incomeByCategory = List.copyOf(incomeByCategory);
        this.expensesByCategory = List.copyOf(expensesByCategory);
    }

    public BigDecimal getTotalIncome() {
        return totalIncome;
    }

    public BigDecimal getTotalExpenses() {
        return totalExpenses;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public boolean hasTransactions() {
        return totalIncome.compareTo(BigDecimal.ZERO) > 0
                || totalExpenses.compareTo(BigDecimal.ZERO) > 0;
    }

    public List<CategoryReport> getIncomeByCategory() {
        return incomeByCategory;
    }

    public List<CategoryReport> getExpensesByCategory() {
        return expensesByCategory;
    }
}
