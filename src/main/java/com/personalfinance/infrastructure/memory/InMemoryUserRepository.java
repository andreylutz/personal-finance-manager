package com.personalfinance.infrastructure.memory;

import com.personalfinance.domain.model.User;
import com.personalfinance.repository.UserRepository;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class InMemoryUserRepository implements UserRepository {
    private final Map<String, User> usersByLogin = new HashMap<>();

    @Override
    public void add(User user) {
        if (user == null) {
            throw new IllegalArgumentException("Пользователь не задан.");
        }
        if (usersByLogin.containsKey(user.getLogin())) {
            throw new IllegalArgumentException("Пользователь с таким логином уже существует.");
        }
        for (User existingUser : usersByLogin.values()) {
            if (existingUser.getId().equals(user.getId())) {
                throw new IllegalArgumentException(
                        "Пользователь с таким идентификатором уже существует.");
            }
        }
        usersByLogin.put(user.getLogin(), user);
    }

    @Override
    public Optional<User> findByLogin(String login) {
        String normalizedLogin = User.normalizeLogin(login);
        return Optional.ofNullable(usersByLogin.get(normalizedLogin));
    }
}
