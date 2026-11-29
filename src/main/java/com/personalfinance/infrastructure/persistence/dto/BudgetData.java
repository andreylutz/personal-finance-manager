package com.personalfinance.infrastructure.persistence.dto;

import java.math.BigDecimal;
import java.util.UUID;

public final class BudgetData {
    private UUID categoryId;
    private BigDecimal limit;

    public UUID getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(UUID categoryId) {
        this.categoryId = categoryId;
    }

    public BigDecimal getLimit() {
        return limit;
    }

    public void setLimit(BigDecimal limit) {
        this.limit = limit;
    }
}
