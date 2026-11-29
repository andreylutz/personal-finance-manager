package com.personalfinance.infrastructure.persistence;

import com.personalfinance.domain.model.User;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.repository.UserStorage;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class PersistentUserRepository implements UserRepository {
    private final UserStorage storage;
    private List<User> users;
    private UserRepository index;

    public PersistentUserRepository(UserStorage storage) {
        if (storage == null) {
            throw new IllegalArgumentException("Хранилище пользователей не задано.");
        }
        this.storage = storage;
        users = List.copyOf(storage.load());
        index = createIndex(users);
    }

    @Override
    public void add(User user) {
        List<User> updatedUsers = new ArrayList<>(users);
        updatedUsers.add(user);
        UserRepository updatedIndex = createIndex(updatedUsers);
        List<User> snapshot = List.copyOf(updatedUsers);
        storage.save(snapshot);
        users = snapshot;
        index = updatedIndex;
    }

    @Override
    public Optional<User> findByLogin(String login) {
        return index.findByLogin(login);
    }

    private UserRepository createIndex(List<User> entries) {
        UserRepository repository = new InMemoryUserRepository();
        for (User user : entries) {
            repository.add(user);
        }
        return repository;
    }
}
