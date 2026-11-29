package com.personalfinance.repository;

import com.personalfinance.domain.model.Wallet;
import java.nio.file.Path;
import java.util.UUID;

public interface FinancialDataStorage {
    void write(Path path, UUID userId, Wallet wallet);

    Wallet read(Path path, UUID userId);
}
