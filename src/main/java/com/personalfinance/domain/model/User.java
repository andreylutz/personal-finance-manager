package com.personalfinance.domain.model;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

public final class User {
    private static final int MIN_LOGIN_LENGTH = 3;
    private static final int MAX_LOGIN_LENGTH = 32;
    private static final Pattern LOGIN_CHARACTERS = Pattern.compile("[a-z0-9_-]+");

    private final UUID id;
    private final String login;
    private final PasswordHash passwordHash;

    public User(UUID id, String login, PasswordHash passwordHash) {
        if (id == null) {
            throw new IllegalArgumentException("Идентификатор пользователя не задан.");
        }
        if (passwordHash == null) {
            throw new IllegalArgumentException("Хеш пароля не задан.");
        }

        this.id = id;
        this.login = normalizeLogin(login);
        this.passwordHash = passwordHash;
    }

    public UUID getId() {
        return id;
    }

    public String getLogin() {
        return login;
    }

    public PasswordHash getPasswordHash() {
        return passwordHash;
    }

    /**
     * Проверяет логин и возвращает единое представление без пробелов по краям и без различия
     * регистра.
     */
    public static String normalizeLogin(String login) {
        if (login == null) {
            throw new IllegalArgumentException("Логин не задан.");
        }

        String normalizedLogin = login.strip().toLowerCase(Locale.ROOT);
        if (normalizedLogin.length() < MIN_LOGIN_LENGTH
                || normalizedLogin.length() > MAX_LOGIN_LENGTH) {
            throw new IllegalArgumentException(
                    "Логин должен содержать от "
                            + MIN_LOGIN_LENGTH
                            + " до "
                            + MAX_LOGIN_LENGTH
                            + " символов.");
        }
        if (!LOGIN_CHARACTERS.matcher(normalizedLogin).matches()) {
            throw new IllegalArgumentException(
                    "Логин может содержать латинские буквы, цифры, символы _ и -.");
        }
        return normalizedLogin;
    }
}
