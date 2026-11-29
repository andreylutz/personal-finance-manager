package com.personalfinance.repository;

import com.personalfinance.domain.model.Wallet;
import java.util.Optional;
import java.util.UUID;

public interface WalletStorage {
    /**
     * Пустой Optional означает отсутствие кошелька в хранилище. Повреждённые данные должны вызывать
     * ошибку, а не заменяться пустым кошельком.
     */
    Optional<Wallet> load(UUID userId);

    void save(UUID userId, Wallet wallet);

    /**
     * Записывает подготовленную пару кошельков; при ошибке второй записи пытается восстановить
     * первую. Атомарность двух файлов при аварийном завершении процесса не гарантируется.
     */
    void saveTransfer(UUID senderId, Wallet senderWallet, UUID recipientId, Wallet recipientWallet);
}
