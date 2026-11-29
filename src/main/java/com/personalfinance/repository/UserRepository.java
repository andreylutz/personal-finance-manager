package com.personalfinance.repository;

import com.personalfinance.domain.model.User;
import java.util.Optional;

public interface UserRepository {
    /**
     * Добавляет нового пользователя. Повторные логин или UUID отклоняются без замены существующей
     * записи.
     *
     * @throws IllegalArgumentException если пользователь не задан либо логин или UUID уже заняты
     */
    void add(User user);

    /**
     * Нормализует логин по правилам User и возвращает пустой Optional, если пользователь не найден.
     *
     * @throws IllegalArgumentException если логин не соответствует правилам User
     */
    Optional<User> findByLogin(String login);
}
