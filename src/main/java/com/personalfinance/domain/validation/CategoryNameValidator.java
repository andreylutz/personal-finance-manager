package com.personalfinance.domain.validation;

import com.personalfinance.domain.model.Category;
import java.util.Collection;

public final class CategoryNameValidator {
    private CategoryNameValidator() {}

    /**
     * Проверяет уникальность имени в пределах типа, исключая категорию с тем же идентификатором.
     */
    public static void requireUnique(Category candidate, Collection<Category> categories) {
        if (candidate == null) {
            throw new IllegalArgumentException("Проверяемая категория не задана.");
        }
        if (categories == null) {
            throw new IllegalArgumentException("Набор категорий не задан.");
        }

        for (Category existingCategory : categories) {
            if (existingCategory == null) {
                throw new IllegalArgumentException("Набор категорий не должен содержать null.");
            }

            if (!existingCategory.getId().equals(candidate.getId())
                    && existingCategory.getType() == candidate.getType()
                    && existingCategory.getName().equalsIgnoreCase(candidate.getName())) {
                throw new IllegalArgumentException(
                        "Категория с таким названием уже существует для выбранного типа.");
            }
        }
    }
}
