package com.personalfinance.service;

import com.personalfinance.domain.model.PasswordHash;
import com.personalfinance.domain.model.User;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.security.PasswordHasher;
import java.util.Optional;
import java.util.UUID;

/**
 * Один экземпляр сервиса хранит состояние одной пользовательской сессии. Массивы паролей не
 * сохраняются и не изменяются; их очищает вызывающий код.
 */
public final class AuthenticationService {
    private static final String INVALID_CREDENTIALS_MESSAGE = "Неверный логин или пароль.";

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private User currentUser;

    public AuthenticationService(UserRepository userRepository, PasswordHasher passwordHasher) {
        if (userRepository == null) {
            throw new IllegalArgumentException("Репозиторий пользователей не задан.");
        }
        if (passwordHasher == null) {
            throw new IllegalArgumentException("Компонент хеширования паролей не задан.");
        }
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
    }

    /** Регистрирует пользователя без автоматического входа. */
    public User register(String login, char[] password) {
        requireLoggedOut();
        String normalizedLogin = User.normalizeLogin(login);
        PasswordHash passwordHash = passwordHasher.hash(password);
        User user = new User(UUID.randomUUID(), normalizedLogin, passwordHash);
        userRepository.add(user);
        return user;
    }

    public User login(String login, char[] password) {
        requireLoggedOut();
        User user =
                userRepository
                        .findByLogin(login)
                        .orElseThrow(
                                () -> new IllegalArgumentException(INVALID_CREDENTIALS_MESSAGE));
        if (!passwordHasher.verify(password, user.getPasswordHash())) {
            throw new IllegalArgumentException(INVALID_CREDENTIALS_MESSAGE);
        }
        currentUser = user;
        return user;
    }

    public Optional<User> getCurrentUser() {
        return Optional.ofNullable(currentUser);
    }

    public void logout() {
        if (currentUser == null) {
            throw new IllegalStateException("Пользователь не авторизован.");
        }
        currentUser = null;
    }

    private void requireLoggedOut() {
        if (currentUser != null) {
            throw new IllegalStateException("Сначала выйдите из текущего аккаунта.");
        }
    }
}
