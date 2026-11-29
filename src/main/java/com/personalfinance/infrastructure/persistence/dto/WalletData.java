package com.personalfinance.infrastructure.persistence.dto;

import java.util.List;
import java.util.UUID;

public final class WalletData {
    private Integer formatVersion;
    private UUID userId;
    private List<CategoryData> categories;
    private List<TransactionData> transactions;
    private List<BudgetData> budgets;

    public Integer getFormatVersion() {
        return formatVersion;
    }

    public void setFormatVersion(Integer formatVersion) {
        this.formatVersion = formatVersion;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public List<CategoryData> getCategories() {
        return categories;
    }

    public void setCategories(List<CategoryData> categories) {
        this.categories = categories;
    }

    public List<TransactionData> getTransactions() {
        return transactions;
    }

    public void setTransactions(List<TransactionData> transactions) {
        this.transactions = transactions;
    }

    public List<BudgetData> getBudgets() {
        return budgets;
    }

    public void setBudgets(List<BudgetData> budgets) {
        this.budgets = budgets;
    }
}
