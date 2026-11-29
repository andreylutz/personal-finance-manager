package com.personalfinance.infrastructure.memory;

import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class InMemoryWalletRepository implements WalletRepository {
    private final Map<UUID, Wallet> walletsByUserId = new HashMap<>();

    @Override
    public Wallet getOrCreate(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("Идентификатор пользователя не задан.");
        }
        return walletsByUserId.computeIfAbsent(userId, id -> new Wallet());
    }
}
