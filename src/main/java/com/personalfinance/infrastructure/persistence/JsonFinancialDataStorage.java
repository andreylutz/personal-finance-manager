package com.personalfinance.infrastructure.persistence;

import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.persistence.dto.FinancialData;
import com.personalfinance.repository.FinancialDataStorage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.util.Objects;
import java.util.UUID;

public final class JsonFinancialDataStorage implements FinancialDataStorage {
    private static final int FORMAT_VERSION = 1;
    private final Path privateDirectory;
    private final JsonFiles files = new JsonFiles();
    private final PersistenceMapper mapper = new PersistenceMapper();

    public JsonFinancialDataStorage(Path privateDirectory) {
        this.privateDirectory =
                Objects.requireNonNull(privateDirectory).toAbsolutePath().normalize();
    }

    @Override
    public void write(Path path, UUID userId, Wallet wallet) {
        Path target = Objects.requireNonNull(path).toAbsolutePath().normalize();
        try {
            if (target.startsWith(privateDirectory)) {
                throw new IllegalArgumentException("Экспорт в каталог внутренних данных запрещён.");
            }
            Files.createDirectories(target.getParent());
            Path privateRoot =
                    Files.exists(privateDirectory)
                            ? privateDirectory.toRealPath()
                            : privateDirectory;
            if (target.getParent().toRealPath().startsWith(privateRoot)) {
                throw new IllegalArgumentException("Экспорт в каталог внутренних данных запрещён.");
            }
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalArgumentException(
                        "Файл уже существует. Выберите другое имя экспорта.");
            }
            FinancialData data = new FinancialData();
            data.setFormatVersion(FORMAT_VERSION);
            data.setWallet(mapper.toWalletData(userId, wallet));
            data.setTotalIncome(wallet.getTotalIncome());
            data.setTotalExpenses(wallet.getTotalExpenses());
            data.setBalance(wallet.getBalance());
            files.write(target, data);
        } catch (IOException exception) {
            throw new PersistenceException("Не удалось подготовить файл экспорта.", exception);
        }
    }

    @Override
    public Wallet read(Path path, UUID userId) {
        FinancialData data =
                files.read(
                                Objects.requireNonNull(path).toAbsolutePath().normalize(),
                                FinancialData.class)
                        .orElseThrow(() -> new PersistenceException("Файл импорта не найден."));
        try {
            if (!Integer.valueOf(FORMAT_VERSION).equals(data.getFormatVersion())
                    || data.getWallet() == null) {
                throw new IllegalArgumentException("Неизвестный формат финансового экспорта.");
            }
            Wallet wallet = mapper.fromWalletData(data.getWallet(), userId);
            requireSameAmount(wallet.getTotalIncome(), data.getTotalIncome());
            requireSameAmount(wallet.getTotalExpenses(), data.getTotalExpenses());
            requireSameAmount(wallet.getBalance(), data.getBalance());
            return wallet;
        } catch (IllegalArgumentException | DateTimeException exception) {
            throw new PersistenceException("Некорректные данные импорта.", exception);
        }
    }

    private void requireSameAmount(BigDecimal expected, BigDecimal actual) {
        if (actual == null || expected.compareTo(actual) != 0) {
            throw new IllegalArgumentException("Итоги отчёта не соответствуют операциям.");
        }
    }
}
