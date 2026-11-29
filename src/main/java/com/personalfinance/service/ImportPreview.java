package com.personalfinance.service;

import com.personalfinance.domain.model.Wallet;
import java.math.BigDecimal;
import java.util.UUID;

public final class ImportPreview {
    private final UUID userId;
    private final Wallet wallet;

    ImportPreview(UUID userId, Wallet wallet) {
        this.userId = userId;
        this.wallet = wallet.copy();
    }

    public int getCategoryCount() {
        return wallet.getCategories().size();
    }

    public int getTransactionCount() {
        return wallet.getHistory().size();
    }

    public BigDecimal getBalance() {
        return wallet.getBalance();
    }

    UUID userId() {
        return userId;
    }

    Wallet walletCopy() {
        return wallet.copy();
    }
}
