package com.personalfinance.repository;

import com.personalfinance.domain.model.User;

import java.util.List;

public interface UserStorage {
    /**
     * Возвращает пользователей из хранилища; отсутствие файла означает пустой список.
     * Повреждённые данные должны вызывать ошибку, а не заменяться пустым списком.
     */
    List<User> load();

    void save(List<User> users);
}
