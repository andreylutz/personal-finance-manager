package com.personalfinance.infrastructure.persistence;

import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.repository.WalletStorage;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PersistentWalletRepository implements WalletRepository {
    private final WalletStorage storage;
    private final Map<UUID, Wallet> walletsByUserId = new HashMap<>();

    public PersistentWalletRepository(WalletStorage storage) {
        if (storage == null) {
            throw new IllegalArgumentException("Хранилище кошельков не задано.");
        }
        this.storage = storage;
    }

    @Override
    public Wallet getOrCreate(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("Идентификатор пользователя не задан.");
        }
        return walletsByUserId.computeIfAbsent(userId, id -> storage.load(id).orElseGet(Wallet::new));
    }

    @Override
    public void save(UUID userId, Wallet wallet) {
        if (userId == null) {
            throw new IllegalArgumentException("Идентификатор пользователя не задан.");
        }
        if (wallet == null) {
            throw new IllegalArgumentException("Кошелёк не задан.");
        }
        storage.save(userId, wallet);
        walletsByUserId.put(userId, wallet);
    }
}
