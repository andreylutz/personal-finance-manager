package com.personalfinance.infrastructure.persistence;

import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.persistence.dto.WalletData;
import com.personalfinance.repository.WalletStorage;

import java.nio.file.Path;
import java.time.DateTimeException;
import java.util.Optional;
import java.util.UUID;

public final class JsonWalletStorage implements WalletStorage {
    private final Path walletDirectory;
    private final JsonFiles files = new JsonFiles();
    private final PersistenceMapper mapper = new PersistenceMapper();

    public JsonWalletStorage(Path dataDirectory) {
        if (dataDirectory == null) {
            throw new IllegalArgumentException("Каталог данных не задан.");
        }
        walletDirectory = dataDirectory.toAbsolutePath().normalize().resolve("wallets");
    }

    @Override
    public Optional<Wallet> load(UUID userId) {
        Optional<WalletData> data = files.read(walletPath(userId), WalletData.class);
        if (data.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.fromWalletData(data.orElseThrow(), userId));
        } catch (IllegalArgumentException | DateTimeException exception) {
            throw new PersistenceException("Некорректные данные кошелька.", exception);
        }
    }

    @Override
    public void save(UUID userId, Wallet wallet) {
        Path path = walletPath(userId);
        WalletData data;
        try {
            data = mapper.toWalletData(userId, wallet);
        } catch (IllegalArgumentException | DateTimeException exception) {
            throw new PersistenceException("Некорректные данные кошелька.", exception);
        }
        files.write(path, data);
    }

    private Path walletPath(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("Идентификатор пользователя не задан.");
        }
        return walletDirectory.resolve(userId + ".json");
    }
}
