package com.personalfinance.service;

import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.FinancialDataStorage;
import com.personalfinance.repository.WalletRepository;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class DataExchangeService {
    private final AuthenticationService authenticationService;
    private final WalletRepository walletRepository;
    private final FinancialDataStorage storage;

    public DataExchangeService(
            AuthenticationService authenticationService,
            WalletRepository walletRepository,
            FinancialDataStorage storage) {
        this.authenticationService = Objects.requireNonNull(authenticationService);
        this.walletRepository = Objects.requireNonNull(walletRepository);
        this.storage = Objects.requireNonNull(storage);
    }

    public void exportData(Path path) {
        User user = currentUser();
        storage.write(path, user.getId(), walletRepository.getOrCreate(user.getId()).copy());
    }

    public ImportPreview previewImport(Path path) {
        User user = currentUser();
        Wallet candidate = storage.read(path, user.getId());
        requireUnchangedTransfers(walletRepository.getOrCreate(user.getId()), candidate);
        return new ImportPreview(user.getId(), candidate);
    }

    public void applyImport(ImportPreview preview) {
        User user = currentUser();
        if (preview == null || !user.getId().equals(preview.userId())) {
            throw new IllegalArgumentException("Импорт подготовлен для другого пользователя.");
        }
        Wallet candidate = preview.walletCopy();
        requireUnchangedTransfers(walletRepository.getOrCreate(user.getId()), candidate);
        walletRepository.save(user.getId(), candidate);
    }

    private User currentUser() {
        return authenticationService
                .getCurrentUser()
                .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
    }

    private void requireUnchangedTransfers(Wallet current, Wallet candidate) {
        Map<UUID, Transaction> existing = transfers(current);
        Map<UUID, Transaction> imported = transfers(candidate);
        if (!existing.keySet().equals(imported.keySet())) {
            throw new IllegalArgumentException(
                    "Импорт не должен добавлять или удалять операции переводов.");
        }
        for (UUID id : existing.keySet()) {
            Transaction first = existing.get(id);
            Transaction second = imported.get(id);
            if (first.getType() != second.getType()
                    || first.getAmount().compareTo(second.getAmount()) != 0
                    || !first.getCategoryId().equals(second.getCategoryId())
                    || !first.getOccurredAt().equals(second.getOccurredAt())
                    || !first.getDescription().equals(second.getDescription())
                    || !first.getTransferId().equals(second.getTransferId())) {
                throw new IllegalArgumentException("Импорт не должен изменять операции переводов.");
            }
        }
    }

    private Map<UUID, Transaction> transfers(Wallet wallet) {
        Map<UUID, Transaction> result = new HashMap<>();
        for (Transaction transaction : wallet.getHistory()) {
            if (transaction.getTransferId().isPresent()) {
                result.put(transaction.getId(), transaction);
            }
        }
        return result;
    }
}
