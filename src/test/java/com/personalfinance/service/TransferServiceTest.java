package com.personalfinance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.TransactionType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.infrastructure.persistence.JsonWalletStorage;
import com.personalfinance.infrastructure.persistence.PersistenceException;
import com.personalfinance.infrastructure.persistence.PersistentWalletRepository;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.security.PasswordHasher;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TransferServiceTest {
    @TempDir Path directory;
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final AuthenticationService authentication =
            new AuthenticationService(users, new PasswordHasher());
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
    private WalletRepository wallets;
    private TransferService transfers;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        wallets = new PersistentWalletRepository(new JsonWalletStorage(directory));
        transfers = new TransferService(authentication, users, wallets, clock);
        alice = authentication.register("alice", "alice-password".toCharArray());
        bob = authentication.register("bob", "bob-password".toCharArray());
        authentication.login("alice", "alice-password".toCharArray());
        Category salary = new Category(UUID.randomUUID(), "Зарплата", CategoryType.INCOME);
        Wallet wallet = wallets.getOrCreate(alice.getId());
        wallet.addCategory(salary);
        wallet.addTransaction(
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.INCOME,
                        new BigDecimal("100.00"),
                        salary,
                        LocalDateTime.now(clock),
                        ""));
    }

    @Test
    void persistsBothSidesWithSharedTransferIdAndIndependentTransactionIds() {
        TransferResult result = transfers.transfer(" BOB ", new BigDecimal("25"));
        Wallet sender = new JsonWalletStorage(directory).load(alice.getId()).orElseThrow();
        Wallet recipient = new JsonWalletStorage(directory).load(bob.getId()).orElseThrow();
        Transaction outgoing = sender.getHistory().get(1);
        Transaction incoming = recipient.getHistory().get(0);

        assertEquals(new BigDecimal("75.00"), sender.getBalance());
        assertEquals(new BigDecimal("25.00"), recipient.getBalance());
        assertEquals(TransactionType.EXPENSE, outgoing.getType());
        assertEquals(TransactionType.INCOME, incoming.getType());
        assertEquals(result.getTransferId(), outgoing.getTransferId().orElseThrow());
        assertEquals(outgoing.getTransferId(), incoming.getTransferId());
        assertNotEquals(outgoing.getId(), incoming.getId());
        assertEquals(LocalDateTime.now(clock), incoming.getOccurredAt());
        assertEquals("bob", result.getRecipientLogin());
        assertEquals(alice.getId(), authentication.getCurrentUser().orElseThrow().getId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.001", "100.01"})
    void rejectsInvalidOrUnaffordableAmountWithoutChangingEitherWallet(String amount) {
        assertThrows(
                IllegalArgumentException.class,
                () -> transfers.transfer("bob", new BigDecimal(amount)));

        assertEquals(new BigDecimal("100.00"), wallets.getOrCreate(alice.getId()).getBalance());
        assertTrue(wallets.getOrCreate(bob.getId()).getHistory().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", " ALICE "})
    void rejectsMissingRecipientAndSelfTransfer(String recipient) {
        assertThrows(
                IllegalArgumentException.class,
                () -> transfers.transfer(recipient, new BigDecimal("1.00")));
        assertEquals(1, wallets.getOrCreate(alice.getId()).getHistory().size());
    }

    @Test
    void requiresCurrentSession() {
        authentication.logout();
        assertThrows(
                IllegalStateException.class,
                () -> transfers.transfer("bob", new BigDecimal("1.00")));
    }

    @Test
    void allowsExactBalanceAndReusesExistingTransferCategories() {
        transfers.transfer("bob", new BigDecimal("25"));
        transfers.transfer("bob", new BigDecimal("75"));

        assertEquals(new BigDecimal("0.00"), wallets.getOrCreate(alice.getId()).getBalance());
        assertEquals(2, wallets.getOrCreate(alice.getId()).getCategories().size());
        assertEquals(1, wallets.getOrCreate(bob.getId()).getCategories().size());
        assertEquals(2, wallets.getOrCreate(bob.getId()).getHistory().size());
    }

    @Test
    void failedPairSaveDoesNotPublishPreparedWallets() {
        Wallet senderBefore = wallets.getOrCreate(alice.getId());
        Wallet recipientBefore = wallets.getOrCreate(bob.getId());
        WalletRepository failing =
                new WalletRepository() {
                    @Override
                    public Wallet getOrCreate(UUID id) {
                        return wallets.getOrCreate(id);
                    }

                    @Override
                    public void save(UUID id, Wallet wallet) {
                        wallets.save(id, wallet);
                    }

                    @Override
                    public void saveTransfer(
                            UUID senderId, Wallet sender, UUID recipientId, Wallet recipient) {
                        throw new PersistenceException("Тестовый сбой сохранения перевода.");
                    }
                };

        assertThrows(
                PersistenceException.class,
                () ->
                        new TransferService(authentication, users, failing, clock)
                                .transfer("bob", new BigDecimal("25")));

        assertEquals(new BigDecimal("100.00"), senderBefore.getBalance());
        assertEquals(1, senderBefore.getCategories().size());
        assertTrue(recipientBefore.getHistory().isEmpty());
        assertTrue(recipientBefore.getCategories().isEmpty());
        assertTrue(new JsonWalletStorage(directory).load(alice.getId()).isEmpty());
    }
}
