package com.personalfinance.service;

import java.math.BigDecimal;
import java.util.UUID;

public final class TransferResult {
    private final UUID transferId;
    private final String recipientLogin;
    private final BigDecimal amount;

    TransferResult(UUID transferId, String recipientLogin, BigDecimal amount) {
        this.transferId = transferId;
        this.recipientLogin = recipientLogin;
        this.amount = amount;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public String getRecipientLogin() {
        return recipientLogin;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
