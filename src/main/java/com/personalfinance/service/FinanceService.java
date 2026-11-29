package com.personalfinance.service;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.TransactionType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class FinanceService {
    private final AuthenticationService authenticationService;
    private final WalletRepository walletRepository;
    private final Clock clock;

    public FinanceService(
            AuthenticationService authenticationService,
            WalletRepository walletRepository,
            Clock clock) {
        if (authenticationService == null) {
            throw new IllegalArgumentException("Сервис авторизации не задан.");
        }
        if (walletRepository == null) {
            throw new IllegalArgumentException("Репозиторий кошельков не задан.");
        }
        if (clock == null) {
            throw new IllegalArgumentException("Источник времени не задан.");
        }
        this.authenticationService = authenticationService;
        this.walletRepository = walletRepository;
        this.clock = clock;
    }

    public Transaction addIncome(UUID categoryId, BigDecimal amount, String description) {
        return addTransaction(TransactionType.INCOME, categoryId, amount, description);
    }

    public Transaction addExpense(UUID categoryId, BigDecimal amount, String description) {
        return addTransaction(TransactionType.EXPENSE, categoryId, amount, description);
    }

    public List<Transaction> getHistory() {
        return getCurrentWallet().getHistory();
    }

    public BigDecimal getBalance() {
        return getCurrentWallet().getBalance();
    }

    private Transaction addTransaction(
            TransactionType type, UUID categoryId, BigDecimal amount, String description) {
        Wallet wallet = getCurrentWallet();
        Category category =
                wallet.findCategory(categoryId)
                        .orElseThrow(() -> new IllegalArgumentException("Категория не найдена."));
        Transaction transaction =
                new Transaction(
                        UUID.randomUUID(),
                        type,
                        amount,
                        category,
                        LocalDateTime.now(clock),
                        description);
        wallet.addTransaction(transaction);
        return transaction;
    }

    private Wallet getCurrentWallet() {
        User user =
                authenticationService
                        .getCurrentUser()
                        .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
        return walletRepository.getOrCreate(user.getId());
    }
}
