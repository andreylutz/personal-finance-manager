package com.personalfinance.repository;

import com.personalfinance.domain.model.Wallet;

import java.util.UUID;

public interface WalletRepository {
    /**
     * Возвращает кошелёк пользователя, создавая пустой при первом обращении.
     * Повторный доступ сохраняет изменения, сделанные в полученном кошельке.
     *
     * @throws IllegalArgumentException если UUID пользователя не задан
     */
    Wallet getOrCreate(UUID userId);
}
