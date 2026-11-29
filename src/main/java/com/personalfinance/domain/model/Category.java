package com.personalfinance.domain.model;

import java.util.UUID;

public final class Category {
    private final UUID id;
    private final String name;
    private final CategoryType type;

    public Category(UUID id, String name, CategoryType type) {
        if (id == null) {
            throw new IllegalArgumentException("Идентификатор категории не задан.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Название категории не должно быть пустым.");
        }
        if (type == null) {
            throw new IllegalArgumentException("Тип категории не задан.");
        }

        this.id = id;
        this.name = name.strip();
        this.type = type;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public CategoryType getType() {
        return type;
    }
}
