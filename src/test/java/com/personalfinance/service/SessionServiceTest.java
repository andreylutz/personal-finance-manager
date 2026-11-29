package com.personalfinance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.infrastructure.memory.InMemoryWalletRepository;
import com.personalfinance.infrastructure.persistence.PersistenceException;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.security.PasswordHasher;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionServiceTest {
    private final AuthenticationService authenticationService =
            new AuthenticationService(new InMemoryUserRepository(), new PasswordHasher());
    private final ControlledWalletRepository walletRepository = new ControlledWalletRepository();
    private final SessionService service =
            new SessionService(authenticationService, walletRepository);

    @Test
    void preparesWalletDuringSuccessfulLogin() {
        User registered = service.register("student", password());

        User loggedIn = service.login("student", password());

        assertEquals(registered.getId(), loggedIn.getId());
        assertEquals(registered.getId(), service.getCurrentUser().orElseThrow().getId());
        assertEquals(1, walletRepository.loadCalls);
    }

    @Test
    void failedWalletLoadEndsAuthenticationAndAllowsRetry() {
        User user = service.register("student", password());
        walletRepository.failLoad = true;

        assertThrows(PersistenceException.class, () -> service.login("student", password()));
        assertTrue(service.getCurrentUser().isEmpty());
        walletRepository.failLoad = false;

        assertEquals(user.getId(), service.login("student", password()).getId());
    }

    @Test
    void wrongPasswordDoesNotLoadWallet() {
        service.register("student", password());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.login("student", "wrong-password".toCharArray()));

        assertEquals(0, walletRepository.loadCalls);
        assertTrue(service.getCurrentUser().isEmpty());
    }

    @Test
    void logoutSavesCurrentWalletAndClosesSession() {
        service.register("student", password());
        User user = service.login("student", password());
        Wallet wallet = walletRepository.getOrCreate(user.getId());
        wallet.addCategory(new Category(UUID.randomUUID(), "Еда", CategoryType.EXPENSE));

        service.logout();

        assertTrue(service.getCurrentUser().isEmpty());
        assertEquals(user.getId(), walletRepository.savedUserId);
        assertSame(wallet, walletRepository.savedWallet);
        assertEquals(1, walletRepository.savedWallet.getCategories().size());
    }

    @Test
    void failedSaveKeepsSessionAndWalletUntilSuccessfulLogout() {
        service.register("alice", password());
        service.register("bob", password());
        User alice = service.login("alice", password());
        Wallet wallet = walletRepository.getOrCreate(alice.getId());
        Category food = new Category(UUID.randomUUID(), "Еда", CategoryType.EXPENSE);
        wallet.addCategory(food);
        walletRepository.failSave = true;

        assertThrows(PersistenceException.class, () -> service.logout());
        assertEquals(alice.getId(), service.getCurrentUser().orElseThrow().getId());
        assertSame(wallet, walletRepository.getOrCreate(alice.getId()));
        assertEquals(food.getId(), wallet.getCategories().get(0).getId());
        assertThrows(IllegalStateException.class, () -> service.login("bob", password()));
        walletRepository.failSave = false;

        service.logout();

        assertTrue(service.getCurrentUser().isEmpty());
        assertSame(wallet, walletRepository.savedWallet);
        assertEquals("bob", service.login("bob", password()).getLogin());
    }

    @Test
    void rejectsLogoutWithoutActiveSession() {
        assertThrows(IllegalStateException.class, () -> service.logout());
    }

    private char[] password() {
        return "study-password".toCharArray();
    }

    private static final class ControlledWalletRepository implements WalletRepository {
        private final WalletRepository delegate = new InMemoryWalletRepository();
        private boolean failLoad;
        private boolean failSave;
        private int loadCalls;
        private UUID savedUserId;
        private Wallet savedWallet;

        @Override
        public Wallet getOrCreate(UUID userId) {
            loadCalls++;
            if (failLoad) {
                throw new PersistenceException("Тестовая ошибка загрузки.");
            }
            return delegate.getOrCreate(userId);
        }

        @Override
        public void save(UUID userId, Wallet wallet) {
            if (failSave) {
                throw new PersistenceException("Тестовая ошибка записи.");
            }
            delegate.save(userId, wallet);
            savedUserId = userId;
            savedWallet = wallet;
        }

        @Override
        public void saveTransfer(
                UUID senderId, Wallet senderWallet, UUID recipientId, Wallet recipientWallet) {
            delegate.saveTransfer(senderId, senderWallet, recipientId, recipientWallet);
        }
    }
}
