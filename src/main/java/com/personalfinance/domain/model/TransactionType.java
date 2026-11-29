package com.personalfinance.domain.model;

public enum TransactionType {
    INCOME(CategoryType.INCOME),
    EXPENSE(CategoryType.EXPENSE);

    private final CategoryType categoryType;

    TransactionType(CategoryType categoryType) {
        this.categoryType = categoryType;
    }

    public CategoryType getCategoryType() {
        return categoryType;
    }
}
