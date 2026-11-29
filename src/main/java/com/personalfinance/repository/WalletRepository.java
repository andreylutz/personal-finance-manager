package com.personalfinance.repository;

import com.personalfinance.domain.model.Wallet;
import java.util.UUID;

public interface WalletRepository {
    /**
     * Возвращает кошелёк пользователя из памяти или хранилища; если данных нет, создаёт пустой.
     * Повторный доступ сохраняет изменения, сделанные в полученном кошельке.
     *
     * @throws IllegalArgumentException если UUID пользователя не задан
     */
    Wallet getOrCreate(UUID userId);

    /**
     * Сохраняет переданный кошелёк пользователя. Постоянная реализация обновляет ссылку в
     * репозитории после успешной записи в хранилище.
     */
    void save(UUID userId, Wallet wallet);

    void saveTransfer(UUID senderId, Wallet senderWallet, UUID recipientId, Wallet recipientWallet);
}
