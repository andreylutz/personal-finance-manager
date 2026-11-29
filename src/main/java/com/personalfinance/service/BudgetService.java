package com.personalfinance.service;

import com.personalfinance.domain.model.Budget;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public final class BudgetService {
    private final AuthenticationService authenticationService;
    private final WalletRepository walletRepository;

    public BudgetService(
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

    public Budget setBudget(UUID categoryId, BigDecimal limit) {
        Wallet wallet = getCurrentWallet();
        Category category = requireCategory(wallet, categoryId);
        Budget budget = new Budget(category, limit);
        wallet.setBudget(budget);
        return budget;
    }

    public Optional<Budget> getBudget(UUID categoryId) {
        Wallet wallet = getCurrentWallet();
        requireCategory(wallet, categoryId);
        return wallet.getBudget(categoryId);
    }

    public Optional<BigDecimal> getSpentAmount(UUID categoryId) {
        Wallet wallet = getCurrentWallet();
        requireCategory(wallet, categoryId);
        return wallet.getBudget(categoryId)
                .map(budget -> budget.calculateSpent(wallet.getHistory()));
    }

    /**
     * Возвращает пустой Optional, если бюджет не установлен, включая случай уже имеющихся расходов.
     */
    public Optional<BigDecimal> getRemainingBudget(UUID categoryId) {
        Wallet wallet = getCurrentWallet();
        requireCategory(wallet, categoryId);
        return wallet.getBudget(categoryId)
                .map(budget -> budget.calculateRemaining(wallet.getHistory()));
    }

    private Category requireCategory(Wallet wallet, UUID categoryId) {
        return wallet.findCategory(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Категория не найдена."));
    }

    private Wallet getCurrentWallet() {
        User user =
                authenticationService
                        .getCurrentUser()
                        .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
        return walletRepository.getOrCreate(user.getId());
    }
}
