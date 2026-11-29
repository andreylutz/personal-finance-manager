package com.personalfinance.infrastructure.persistence;

import com.personalfinance.domain.model.Budget;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.PasswordHash;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.TransactionType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.persistence.dto.BudgetData;
import com.personalfinance.infrastructure.persistence.dto.CategoryData;
import com.personalfinance.infrastructure.persistence.dto.TransactionData;
import com.personalfinance.infrastructure.persistence.dto.UserData;
import com.personalfinance.infrastructure.persistence.dto.UsersData;
import com.personalfinance.infrastructure.persistence.dto.WalletData;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class PersistenceMapper {
    private static final int FORMAT_VERSION = 1;

    UsersData toUsersData(List<User> users) {
        List<UserData> entries = new ArrayList<>();
        for (User user : requireValue(users, "Список пользователей не задан.")) {
            requireValue(user, "Пользователь не задан.");
            UserData entry = new UserData();
            entry.setId(user.getId());
            entry.setLogin(user.getLogin());
            entry.setSalt(Base64.getEncoder().encodeToString(user.getPasswordHash().getSalt()));
            entry.setHash(Base64.getEncoder().encodeToString(user.getPasswordHash().getHash()));
            entry.setIterations(user.getPasswordHash().getIterations());
            entries.add(entry);
        }
        UsersData data = new UsersData();
        data.setFormatVersion(FORMAT_VERSION);
        data.setUsers(entries);
        fromUsersData(data);
        return data;
    }

    List<User> fromUsersData(UsersData data) {
        requireVersion(data.getFormatVersion());
        List<User> users = new ArrayList<>();
        Set<UUID> identifiers = new HashSet<>();
        Set<String> logins = new HashSet<>();
        for (UserData entry : requireValue(data.getUsers(), "Список пользователей не задан.")) {
            requireValue(entry, "Запись пользователя не задана.");
            byte[] salt =
                    Base64.getDecoder().decode(requireValue(entry.getSalt(), "Соль не задана."));
            byte[] hash =
                    Base64.getDecoder().decode(requireValue(entry.getHash(), "Хеш не задан."));
            int iterations = requireValue(entry.getIterations(), "Количество итераций не задано.");
            User user =
                    new User(
                            entry.getId(),
                            entry.getLogin(),
                            new PasswordHash(salt, hash, iterations));
            if (!identifiers.add(user.getId()) || !logins.add(user.getLogin())) {
                throw new IllegalArgumentException(
                        "В файле есть повторяющиеся UUID или логины пользователей.");
            }
            users.add(user);
        }
        return List.copyOf(users);
    }

    WalletData toWalletData(UUID userId, Wallet wallet) {
        requireValue(wallet, "Кошелёк не задан.");
        List<CategoryData> categories = new ArrayList<>();
        for (Category category : wallet.getCategories()) {
            CategoryData entry = new CategoryData();
            entry.setId(category.getId());
            entry.setName(category.getName());
            entry.setType(category.getType().name());
            categories.add(entry);
        }
        List<TransactionData> transactions = new ArrayList<>();
        for (Transaction transaction : wallet.getHistory()) {
            TransactionData entry = new TransactionData();
            entry.setId(transaction.getId());
            entry.setType(transaction.getType().name());
            entry.setAmount(transaction.getAmount());
            entry.setCategoryId(transaction.getCategoryId());
            entry.setOccurredAt(transaction.getOccurredAt().toString());
            entry.setDescription(transaction.getDescription());
            entry.setTransferId(transaction.getTransferId().orElse(null));
            transactions.add(entry);
        }
        List<BudgetData> budgets = new ArrayList<>();
        for (Budget budget : wallet.getBudgets()) {
            BudgetData entry = new BudgetData();
            entry.setCategoryId(budget.getCategoryId());
            entry.setLimit(budget.getLimit());
            budgets.add(entry);
        }
        WalletData data = new WalletData();
        data.setFormatVersion(FORMAT_VERSION);
        data.setUserId(userId);
        data.setCategories(categories);
        data.setTransactions(transactions);
        data.setBudgets(budgets);
        // До записи проверяем связи теми же правилами, что применяются при загрузке.
        fromWalletData(data, userId);
        return data;
    }

    Wallet fromWalletData(WalletData data, UUID userId) {
        requireVersion(data.getFormatVersion());
        if (!userId.equals(data.getUserId())) {
            throw new IllegalArgumentException("Кошелёк принадлежит другому пользователю.");
        }
        Wallet wallet = new Wallet();
        for (CategoryData entry :
                requireValue(data.getCategories(), "Список категорий не задан.")) {
            requireValue(entry, "Запись категории не задана.");
            CategoryType type =
                    CategoryType.valueOf(requireValue(entry.getType(), "Тип категории не задан."));
            wallet.addCategory(new Category(entry.getId(), entry.getName(), type));
        }
        Set<UUID> transferIds = new HashSet<>();
        for (TransactionData entry :
                requireValue(data.getTransactions(), "История операций не задана.")) {
            requireValue(entry, "Запись операции не задана.");
            Category category = requireCategory(wallet, entry.getCategoryId());
            TransactionType type =
                    TransactionType.valueOf(
                            requireValue(entry.getType(), "Тип операции не задан."));
            LocalDateTime occurredAt =
                    LocalDateTime.parse(
                            requireValue(entry.getOccurredAt(), "Дата операции не задана."));
            if (entry.getTransferId() != null && !transferIds.add(entry.getTransferId())) {
                throw new IllegalArgumentException("Повторяющийся идентификатор перевода.");
            }
            wallet.addTransaction(
                    new Transaction(
                            entry.getId(),
                            type,
                            entry.getAmount(),
                            category,
                            occurredAt,
                            entry.getDescription(),
                            entry.getTransferId()));
        }
        Set<UUID> budgetCategories = new HashSet<>();
        for (BudgetData entry : requireValue(data.getBudgets(), "Список бюджетов не задан.")) {
            requireValue(entry, "Запись бюджета не задана.");
            Category category = requireCategory(wallet, entry.getCategoryId());
            if (!budgetCategories.add(category.getId())) {
                throw new IllegalArgumentException("В файле есть повторяющийся бюджет категории.");
            }
            wallet.setBudget(new Budget(category, entry.getLimit()));
        }
        return wallet;
    }

    private Category requireCategory(Wallet wallet, UUID categoryId) {
        return wallet.findCategory(categoryId)
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        "Категория из сохранённых данных не найдена."));
    }

    private void requireVersion(Integer version) {
        if (!Integer.valueOf(FORMAT_VERSION).equals(version)) {
            throw new IllegalArgumentException("Версия формата не поддерживается.");
        }
    }

    private <T> T requireValue(T value, String message) {
        if (value == null) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }
}
