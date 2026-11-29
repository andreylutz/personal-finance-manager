package com.personalfinance.service;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.TransactionType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.util.MoneyUtils;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

public final class TransferService {
    private static final String TRANSFER_CATEGORY = "Переводы";
    private final AuthenticationService authenticationService;
    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final Clock clock;

    public TransferService(
            AuthenticationService authenticationService,
            UserRepository userRepository,
            WalletRepository walletRepository,
            Clock clock) {
        this.authenticationService = Objects.requireNonNull(authenticationService);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.walletRepository = Objects.requireNonNull(walletRepository);
        this.clock = Objects.requireNonNull(clock);
    }

    public TransferResult transfer(String recipientLogin, BigDecimal amount) {
        User sender =
                authenticationService
                        .getCurrentUser()
                        .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
        User recipient =
                userRepository
                        .findByLogin(recipientLogin)
                        .orElseThrow(() -> new IllegalArgumentException("Получатель не найден."));
        if (sender.getId().equals(recipient.getId())) {
            throw new IllegalArgumentException("Нельзя переводить самому себе.");
        }
        BigDecimal normalizedAmount = MoneyUtils.requirePositive(amount);
        Wallet senderOriginal = walletRepository.getOrCreate(sender.getId());
        if (senderOriginal.getBalance().compareTo(normalizedAmount) < 0) {
            throw new IllegalArgumentException("Недостаточно средств для перевода.");
        }
        Wallet senderWallet = senderOriginal.copy();
        Wallet recipientWallet = walletRepository.getOrCreate(recipient.getId()).copy();
        UUID transferId = UUID.randomUUID();
        LocalDateTime occurredAt = LocalDateTime.now(clock);
        Category outgoing = transferCategory(senderWallet, CategoryType.EXPENSE);
        Category incoming = transferCategory(recipientWallet, CategoryType.INCOME);
        senderWallet.addTransaction(
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.EXPENSE,
                        normalizedAmount,
                        outgoing,
                        occurredAt,
                        "Перевод пользователю " + recipient.getLogin(),
                        transferId));
        recipientWallet.addTransaction(
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.INCOME,
                        normalizedAmount,
                        incoming,
                        occurredAt,
                        "Перевод от " + sender.getLogin(),
                        transferId));
        walletRepository.saveTransfer(
                sender.getId(), senderWallet, recipient.getId(), recipientWallet);
        return new TransferResult(transferId, recipient.getLogin(), normalizedAmount);
    }

    private Category transferCategory(Wallet wallet, CategoryType type) {
        for (Category category : wallet.getCategories()) {
            if (category.getType() == type
                    && category.getName().equalsIgnoreCase(TRANSFER_CATEGORY)) {
                return category;
            }
        }
        Category category = new Category(UUID.randomUUID(), TRANSFER_CATEGORY, type);
        wallet.addCategory(category);
        return category;
    }
}
