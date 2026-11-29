package com.personalfinance.service;

import com.personalfinance.domain.model.Category;

import java.util.Objects;
import java.util.Optional;

/**
 * Предупреждения равны по типу и UUID категории: переименование не создаёт новое событие.
 * Для предупреждений о кошельке категория отсутствует.
 */
public final class FinancialAlert {
    private final AlertType type;
    private final Optional<Category> category;

    FinancialAlert(AlertType type, Category category) {
        this.type = type;
        this.category = Optional.ofNullable(category);
    }

    public AlertType getType() {
        return type;
    }

    public Optional<Category> getCategory() {
        return category;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof FinancialAlert other)) {
            return false;
        }
        return type == other.type
                && category.map(Category::getId).equals(other.category.map(Category::getId));
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, category.map(Category::getId));
    }
}
