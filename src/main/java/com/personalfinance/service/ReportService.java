package com.personalfinance.service;

import com.personalfinance.domain.model.Budget;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class ReportService {
    private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

    private final AuthenticationService authenticationService;
    private final WalletRepository walletRepository;

    public ReportService(
            AuthenticationService authenticationService, WalletRepository walletRepository) {
        if (authenticationService == null) {
            throw new IllegalArgumentException("Сервис авторизации не задан.");
        }
        if (walletRepository == null) {
            throw new IllegalArgumentException("Репозиторий кошельков не задан.");
        }
        this.authenticationService = authenticationService;
        this.walletRepository = walletRepository;
    }

    public FinancialReport generateReport() {
        return generateReport(Set.of(), null, null);
    }

    /**
     * Пустой набор категорий означает все категории, null вместо даты — отсутствие границы. Даты
     * включаются целиком. Остатки бюджетов рассчитываются по всей истории кошелька.
     */
    public FinancialReport generateReport(
            Set<UUID> categoryIds, LocalDate startDate, LocalDate endDate) {
        Wallet wallet = getCurrentWallet();
        List<Transaction> history = wallet.getHistory();
        Set<UUID> selectedIds = validateCategoryIds(wallet, categoryIds);
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("Дата начала не должна быть позже даты окончания.");
        }

        List<Transaction> selectedHistory = filterHistory(history, selectedIds, startDate, endDate);
        return createReport(wallet, selectedIds, selectedHistory, history);
    }

    private FinancialReport createReport(
            Wallet wallet,
            Set<UUID> selectedIds,
            List<Transaction> selectedHistory,
            List<Transaction> fullHistory) {
        Map<UUID, BigDecimal> categoryTotals = calculateCategoryTotals(selectedHistory);
        List<CategoryReport> incomeByCategory = new ArrayList<>();
        List<CategoryReport> expensesByCategory = new ArrayList<>();
        BigDecimal totalIncome = ZERO_AMOUNT;
        BigDecimal totalExpenses = ZERO_AMOUNT;

        for (Category category : wallet.getCategories()) {
            if (!selectedIds.isEmpty() && !selectedIds.contains(category.getId())) {
                continue;
            }
            BigDecimal totalAmount = categoryTotals.getOrDefault(category.getId(), ZERO_AMOUNT);
            Optional<Budget> budget = wallet.getBudget(category.getId());
            CategoryReport categoryReport =
                    new CategoryReport(
                            category,
                            totalAmount,
                            budget.map(Budget::getLimit),
                            budget.map(value -> value.calculateRemaining(fullHistory)));
            if (category.getType() == CategoryType.INCOME) {
                incomeByCategory.add(categoryReport);
                totalIncome = totalIncome.add(totalAmount);
            } else {
                expensesByCategory.add(categoryReport);
                totalExpenses = totalExpenses.add(totalAmount);
            }
        }

        return new FinancialReport(
                totalIncome,
                totalExpenses,
                totalIncome.subtract(totalExpenses),
                incomeByCategory,
                expensesByCategory);
    }

    private Set<UUID> validateCategoryIds(Wallet wallet, Set<UUID> categoryIds) {
        if (categoryIds == null) {
            throw new IllegalArgumentException("Набор категорий не задан.");
        }
        for (UUID categoryId : categoryIds) {
            wallet.findCategory(categoryId)
                    .orElseThrow(
                            () ->
                                    new IllegalArgumentException(
                                            "Категория не найдена в текущем кошельке."));
        }
        return Set.copyOf(categoryIds);
    }

    private List<Transaction> filterHistory(
            List<Transaction> history,
            Set<UUID> selectedIds,
            LocalDate startDate,
            LocalDate endDate) {
        List<Transaction> result = new ArrayList<>();
        for (Transaction transaction : history) {
            if (!selectedIds.isEmpty() && !selectedIds.contains(transaction.getCategoryId())) {
                continue;
            }
            LocalDate date = transaction.getOccurredAt().toLocalDate();
            if (startDate != null && date.isBefore(startDate)) {
                continue;
            }
            if (endDate != null && date.isAfter(endDate)) {
                continue;
            }
            result.add(transaction);
        }
        return result;
    }

    private Map<UUID, BigDecimal> calculateCategoryTotals(List<Transaction> history) {
        Map<UUID, BigDecimal> totals = new HashMap<>();
        for (Transaction transaction : history) {
            UUID categoryId = transaction.getCategoryId();
            BigDecimal currentAmount = totals.getOrDefault(categoryId, ZERO_AMOUNT);
            totals.put(categoryId, currentAmount.add(transaction.getAmount()));
        }
        return totals;
    }

    private Wallet getCurrentWallet() {
        User user =
                authenticationService
                        .getCurrentUser()
                        .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
        return walletRepository.getOrCreate(user.getId());
    }
}
