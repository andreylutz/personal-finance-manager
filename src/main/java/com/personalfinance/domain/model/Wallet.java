package com.personalfinance.domain.model;

import com.personalfinance.domain.validation.CategoryNameValidator;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class Wallet {
    private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

    private final List<Transaction> transactions = new ArrayList<>();
    private final Map<UUID, Budget> budgets = new HashMap<>();
    private final Map<UUID, Category> categories = new LinkedHashMap<>();

    public void addCategory(Category category) {
        if (category == null) {
            throw new IllegalArgumentException("Категория не задана.");
        }
        if (categories.containsKey(category.getId())) {
            throw new IllegalArgumentException("Категория с таким идентификатором уже существует.");
        }
        CategoryNameValidator.requireUnique(category, categories.values());
        categories.put(category.getId(), category);
    }

    /** Возвращает неизменяемый снимок категорий в порядке добавления. */
    public List<Category> getCategories() {
        return List.copyOf(categories.values());
    }

    public Optional<Category> findCategory(UUID categoryId) {
        if (categoryId == null) {
            throw new IllegalArgumentException("Идентификатор категории не задан.");
        }
        return Optional.ofNullable(categories.get(categoryId));
    }

    /** Заменяет представление категории, сохраняя UUID, тип и порядок в списке. */
    public Category renameCategory(UUID categoryId, String newName) {
        Category existingCategory =
                findCategory(categoryId)
                        .orElseThrow(() -> new IllegalArgumentException("Категория не найдена."));

        Category renamedCategory = new Category(categoryId, newName, existingCategory.getType());
        CategoryNameValidator.requireUnique(renamedCategory, categories.values());
        categories.put(categoryId, renamedCategory);
        return renamedCategory;
    }

    public void addTransaction(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Операция не задана.");
        }
        Category category =
                findCategory(transaction.getCategoryId())
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Категория операции не найдена в кошельке."));
        if (category.getType() != transaction.getType().getCategoryType()) {
            throw new IllegalArgumentException("Тип операции не соответствует категории кошелька.");
        }

        for (Transaction existingTransaction : transactions) {
            if (existingTransaction.getId().equals(transaction.getId())) {
                throw new IllegalArgumentException(
                        "Операция с таким идентификатором уже существует.");
            }
        }

        transactions.add(transaction);
    }

    /** Возвращает неизменяемый снимок истории в порядке добавления операций. */
    public List<Transaction> getHistory() {
        return List.copyOf(transactions);
    }

    public void setBudget(Budget budget) {
        if (budget == null) {
            throw new IllegalArgumentException("Бюджет не задан.");
        }
        Category category =
                findCategory(budget.getCategoryId())
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Категория бюджета не найдена в кошельке."));
        if (category.getType() != CategoryType.EXPENSE) {
            throw new IllegalArgumentException(
                    "Бюджет можно установить только для категории расходов.");
        }
        budgets.put(budget.getCategoryId(), budget);
    }

    /**
     * Пустой Optional означает отсутствие бюджета; установленный нулевой лимит возвращается как
     * бюджет.
     */
    public Optional<Budget> getBudget(UUID categoryId) {
        if (categoryId == null) {
            throw new IllegalArgumentException("Идентификатор категории не задан.");
        }
        return Optional.ofNullable(budgets.get(categoryId));
    }

    public List<Budget> getBudgets() {
        return List.copyOf(budgets.values());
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

    public Wallet copy() {
        Wallet copy = new Wallet();
        for (Category category : categories.values()) {
            copy.addCategory(category);
        }
        for (Transaction transaction : transactions) {
            copy.addTransaction(transaction);
        }
        for (Budget budget : budgets.values()) {
            copy.setBudget(budget);
        }
        return copy;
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
