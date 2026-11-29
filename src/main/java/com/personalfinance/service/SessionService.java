package com.personalfinance.service;

import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletRepository;
import java.util.Optional;

public final class SessionService {
    private final AuthenticationService authenticationService;
    private final WalletRepository walletRepository;

    public SessionService(
            AuthenticationService authenticationService, WalletRepository walletRepository) {
        if (authenticationService == null) {
            throw new IllegalArgumentException("Сервис авторизации не задан.");
        }
        if (walletRepository == null) {
            throw new IllegalArgumentException("Репозиторий кошельков не задан.");
        }
        this.authenticationService = authenticationService;
        this.walletRepository = walletRepository;
    }

    public User register(String login, char[] password) {
        return authenticationService.register(login, password);
    }

    public User login(String login, char[] password) {
        User user = authenticationService.login(login, password);
        try {
            walletRepository.getOrCreate(user.getId());
        } catch (RuntimeException exception) {
            authenticationService.logout();
            throw exception;
        }
        return user;
    }

    public Optional<User> getCurrentUser() {
        return authenticationService.getCurrentUser();
    }

    /** Закрывает сессию только после успешного сохранения кошелька. */
    public void logout() {
        User user =
                authenticationService
                        .getCurrentUser()
                        .orElseThrow(
                                () -> new IllegalStateException("Пользователь не авторизован."));
        Wallet wallet = walletRepository.getOrCreate(user.getId());
        walletRepository.save(user.getId(), wallet);
        authenticationService.logout();
    }
}
