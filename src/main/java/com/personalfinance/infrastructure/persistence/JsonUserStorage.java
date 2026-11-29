package com.personalfinance.infrastructure.persistence;

import com.personalfinance.domain.model.User;
import com.personalfinance.infrastructure.persistence.dto.UsersData;
import com.personalfinance.repository.UserStorage;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class JsonUserStorage implements UserStorage {
    private final Path path;
    private final JsonFiles files = new JsonFiles();
    private final PersistenceMapper mapper = new PersistenceMapper();

    public JsonUserStorage(Path dataDirectory) {
        if (dataDirectory == null) {
            throw new IllegalArgumentException("Каталог данных не задан.");
        }
        path = dataDirectory.toAbsolutePath().normalize().resolve("users.json");
    }

    @Override
    public List<User> load() {
        Optional<UsersData> data = files.read(path, UsersData.class);
        if (data.isEmpty()) {
            return List.of();
        }
        try {
            return mapper.fromUsersData(data.orElseThrow());
        } catch (IllegalArgumentException exception) {
            throw new PersistenceException("Некорректные данные пользователей.", exception);
        }
    }

    @Override
    public void save(List<User> users) {
        UsersData data;
        try {
            data = mapper.toUsersData(users);
        } catch (IllegalArgumentException exception) {
            throw new PersistenceException("Некорректные данные пользователей.", exception);
        }
        files.write(path, data);
    }
}
