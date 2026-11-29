package com.personalfinance.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.PasswordHash;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.TransactionType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.repository.UserStorage;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.repository.WalletStorage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PersistentRepositoriesTest {
    @TempDir Path directory;

    @Test
    void addedUserIsAvailableAfterRecreatingRepository() {
        User alice = createUser("alice");
        UserRepository repository = new PersistentUserRepository(new JsonUserStorage(directory));

        repository.add(alice);
        UserRepository restarted = new PersistentUserRepository(new JsonUserStorage(directory));

        assertEquals(alice.getId(), restarted.findByLogin("  ALICE  ").orElseThrow().getId());
    }

    @Test
    void duplicateUserDoesNotChangeExistingFileOrIndex() throws IOException {
        User alice = createUser("alice");
        UserRepository repository = new PersistentUserRepository(new JsonUserStorage(directory));
        repository.add(alice);
        String original = Files.readString(directory.resolve("users.json"), StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class, () -> repository.add(createUser("ALICE")));
        assertThrows(
                IllegalArgumentException.class,
                () -> repository.add(new User(alice.getId(), "bob", alice.getPasswordHash())));

        assertEquals(alice.getId(), repository.findByLogin("alice").orElseThrow().getId());
        assertTrue(repository.findByLogin("bob").isEmpty());
        assertEquals(
                original,
                Files.readString(directory.resolve("users.json"), StandardCharsets.UTF_8));
    }

    @Test
    void failedUserSaveDoesNotPublishRegistrationAndAllowsRetry() {
        ControlledUserStorage storage = new ControlledUserStorage();
        UserRepository repository = new PersistentUserRepository(storage);
        User alice = createUser("alice");
        User bob = createUser("bob");
        repository.add(alice);
        storage.failSave = true;

        assertThrows(PersistenceException.class, () -> repository.add(bob));
        assertTrue(repository.findByLogin("bob").isEmpty());
        assertEquals(alice.getId(), repository.findByLogin("alice").orElseThrow().getId());
        assertEquals(1, new JsonUserStorage(directory).load().size());
        storage.failSave = false;

        repository.add(bob);

        assertEquals(
                bob.getId(),
                new PersistentUserRepository(new JsonUserStorage(directory))
                        .findByLogin("bob")
                        .orElseThrow()
                        .getId());
    }

    @Test
    void corruptedUserFileDoesNotBecomeEmptyRegistry() throws IOException {
        Path path = directory.resolve("users.json");
        Files.writeString(path, "{", StandardCharsets.UTF_8);

        assertThrows(
                PersistenceException.class,
                () -> new PersistentUserRepository(new JsonUserStorage(directory)));

        assertEquals("{", Files.readString(path, StandardCharsets.UTF_8));
    }

    @Test
    void walletIsLoadedOnceAndKeepsChangesInMemory() {
        ControlledWalletStorage storage = new ControlledWalletStorage();
        WalletRepository repository = new PersistentWalletRepository(storage);
        UUID userId = UUID.randomUUID();

        Wallet wallet = repository.getOrCreate(userId);
        wallet.addCategory(new Category(UUID.randomUUID(), "Еда", CategoryType.EXPENSE));

        assertSame(wallet, repository.getOrCreate(userId));
        assertEquals(1, repository.getOrCreate(userId).getCategories().size());
        assertEquals(1, storage.loadCalls);
    }

    @Test
    void savedWalletIsAvailableAfterRecreatingRepository() {
        UUID userId = UUID.randomUUID();
        Wallet wallet = walletWithIncome("100.25");
        WalletRepository repository =
                new PersistentWalletRepository(new JsonWalletStorage(directory));

        repository.save(userId, wallet);
        Wallet restored =
                new PersistentWalletRepository(new JsonWalletStorage(directory))
                        .getOrCreate(userId);

        assertEquals(0, new BigDecimal("100.25").compareTo(restored.getBalance()));
        assertEquals(wallet.getHistory().get(0).getId(), restored.getHistory().get(0).getId());
    }

    @Test
    void failedSaveDoesNotReplaceCachedWalletOrPreviouslySavedData() {
        UUID userId = UUID.randomUUID();
        ControlledWalletStorage storage = new ControlledWalletStorage();
        WalletRepository repository = new PersistentWalletRepository(storage);
        Wallet original = walletWithIncome("100");
        repository.save(userId, original);
        storage.failSave = true;

        assertThrows(
                PersistenceException.class, () -> repository.save(userId, walletWithIncome("200")));

        assertSame(original, repository.getOrCreate(userId));
        assertEquals(
                0,
                new BigDecimal("100.00")
                        .compareTo(
                                new JsonWalletStorage(directory)
                                        .load(userId)
                                        .orElseThrow()
                                        .getBalance()));
    }

    @Test
    void failedLoadDoesNotCacheEmptyWalletAndCanBeRetriedAfterRepair() throws IOException {
        UUID userId = UUID.randomUUID();
        Path path = directory.resolve("wallets").resolve(userId + ".json");
        Files.createDirectories(path.getParent());
        Files.writeString(path, "{", StandardCharsets.UTF_8);
        WalletRepository repository =
                new PersistentWalletRepository(new JsonWalletStorage(directory));

        assertThrows(PersistenceException.class, () -> repository.getOrCreate(userId));
        assertEquals("{", Files.readString(path, StandardCharsets.UTF_8));
        new JsonWalletStorage(directory).save(userId, walletWithIncome("100"));

        assertEquals(
                0, new BigDecimal("100.00").compareTo(repository.getOrCreate(userId).getBalance()));
    }

    private User createUser(String login) {
        return new User(
                UUID.randomUUID(),
                login,
                new PasswordHash(
                        new byte[PasswordHash.SALT_LENGTH_BYTES],
                        new byte[PasswordHash.HASH_LENGTH_BYTES],
                        600_000));
    }

    private Wallet walletWithIncome(String amount) {
        Wallet wallet = new Wallet();
        Category salary = new Category(UUID.randomUUID(), "Зарплата", CategoryType.INCOME);
        wallet.addCategory(salary);
        wallet.addTransaction(
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.INCOME,
                        new BigDecimal(amount),
                        salary,
                        LocalDateTime.of(2026, 11, 29, 12, 0),
                        ""));
        return wallet;
    }

    private final class ControlledUserStorage implements UserStorage {
        private final UserStorage delegate = new JsonUserStorage(directory);
        private boolean failSave;

        @Override
        public List<User> load() {
            return delegate.load();
        }

        @Override
        public void save(List<User> users) {
            if (failSave) {
                throw new PersistenceException("Тестовая ошибка записи пользователей.");
            }
            delegate.save(users);
        }
    }

    private final class ControlledWalletStorage implements WalletStorage {
        private final WalletStorage delegate = new JsonWalletStorage(directory);
        private boolean failSave;
        private int loadCalls;

        @Override
        public Optional<Wallet> load(UUID userId) {
            loadCalls++;
            return delegate.load(userId);
        }

        @Override
        public void save(UUID userId, Wallet wallet) {
            if (failSave) {
                throw new PersistenceException("Тестовая ошибка записи кошелька.");
            }
            delegate.save(userId, wallet);
        }

        @Override
        public void saveTransfer(
                UUID senderId, Wallet senderWallet, UUID recipientId, Wallet recipientWallet) {
            delegate.saveTransfer(senderId, senderWallet, recipientId, recipientWallet);
        }
    }
}
