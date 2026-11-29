package com.personalfinance.service;

import com.personalfinance.domain.model.Budget;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class ReportService {
    private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

    private final AuthenticationService authenticationService;
    private final WalletRepository walletRepository;

    public ReportService(AuthenticationService authenticationService, WalletRepository walletRepository) {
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
        Wallet wallet = getCurrentWallet();
        List<Transaction> history = wallet.getHistory();
        Map<UUID, BigDecimal> categoryTotals = calculateCategoryTotals(history);
        List<CategoryReport> incomeByCategory = new ArrayList<>();
        List<CategoryReport> expensesByCategory = new ArrayList<>();

        for (Category category : wallet.getCategories()) {
            BigDecimal totalAmount = categoryTotals.getOrDefault(category.getId(), ZERO_AMOUNT);
            Optional<Budget> budget = wallet.getBudget(category.getId());
            CategoryReport categoryReport = new CategoryReport(category, totalAmount,
                    budget.map(Budget::getLimit),
                    budget.map(value -> value.calculateRemaining(history)));
            if (category.getType() == CategoryType.INCOME) {
                incomeByCategory.add(categoryReport);
            } else {
                expensesByCategory.add(categoryReport);
            }
        }

        return new FinancialReport(wallet.getTotalIncome(), wallet.getTotalExpenses(), wallet.getBalance(),
                incomeByCategory, expensesByCategory);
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
        User user = authenticationService.getCurrentUser()
                .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
        return walletRepository.getOrCreate(user.getId());
    }
}
