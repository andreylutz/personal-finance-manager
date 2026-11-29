package com.personalfinance.service;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletRepository;
import java.util.List;
import java.util.UUID;

public final class CategoryService {
    private final AuthenticationService authenticationService;
    private final WalletRepository walletRepository;

    public CategoryService(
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

    public Category createCategory(String name, CategoryType type) {
        Wallet wallet = getCurrentWallet();
        Category category = new Category(UUID.randomUUID(), name, type);
        wallet.addCategory(category);
        return category;
    }

    public List<Category> getCategories() {
        return getCurrentWallet().getCategories();
    }

    public Category renameCategory(UUID categoryId, String newName) {
        return getCurrentWallet().renameCategory(categoryId, newName);
    }

    private Wallet getCurrentWallet() {
        User user =
                authenticationService
                        .getCurrentUser()
                        .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
        return walletRepository.getOrCreate(user.getId());
    }
}
