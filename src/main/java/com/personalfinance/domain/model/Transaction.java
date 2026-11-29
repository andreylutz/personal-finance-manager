package com.personalfinance.domain.model;

import com.personalfinance.util.MoneyUtils;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Ссылка на категорию хранится по идентификатору для сохранения связи при переименовании.
 * Отсутствующее описание представлено пустой строкой.
 */
public final class Transaction {
    private final UUID id;
    private final TransactionType type;
    private final BigDecimal amount;
    private final UUID categoryId;
    private final LocalDateTime occurredAt;
    private final String description;
    private final UUID transferId;

    public Transaction(
            UUID id,
            TransactionType type,
            BigDecimal amount,
            Category category,
            LocalDateTime occurredAt,
            String description) {
        this(id, type, amount, category, occurredAt, description, null);
    }

    public Transaction(
            UUID id,
            TransactionType type,
            BigDecimal amount,
            Category category,
            LocalDateTime occurredAt,
            String description,
            UUID transferId) {
        if (id == null) {
            throw new IllegalArgumentException("Идентификатор операции не задан.");
        }
        if (type == null) {
            throw new IllegalArgumentException("Тип операции не задан.");
        }
        if (category == null) {
            throw new IllegalArgumentException("Категория операции не задана.");
        }
        if (occurredAt == null) {
            throw new IllegalArgumentException("Дата и время операции не заданы.");
        }
        if (type.getCategoryType() != category.getType()) {
            throw new IllegalArgumentException(
                    "Тип операции должен соответствовать типу категории.");
        }

        this.id = id;
        this.type = type;
        this.amount = MoneyUtils.requirePositive(amount);
        this.categoryId = category.getId();
        this.occurredAt = occurredAt;
        this.description = description == null ? "" : description.strip();
        this.transferId = transferId;
    }

    public UUID getId() {
        return id;
    }

    public TransactionType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public String getDescription() {
        return description;
    }

    public Optional<UUID> getTransferId() {
        return Optional.ofNullable(transferId);
    }
}
