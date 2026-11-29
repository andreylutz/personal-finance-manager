package com.personalfinance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.Budget;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.TransactionType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.infrastructure.memory.InMemoryWalletRepository;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.security.PasswordHasher;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CategoryServiceTest {
    private final AuthenticationService authenticationService =
            new AuthenticationService(new InMemoryUserRepository(), new PasswordHasher());
    private final WalletRepository walletRepository = new InMemoryWalletRepository();
    private final CategoryService service =
            new CategoryService(authenticationService, walletRepository);

    @Test
    void rejectsAllCategoryOperationsWithoutAuthentication() {
        assertThrows(
                IllegalStateException.class,
                () -> service.createCategory("Еда", CategoryType.EXPENSE));
        assertThrows(IllegalStateException.class, () -> service.getCategories());
        assertThrows(
                IllegalStateException.class,
                () -> service.renameCategory(UUID.randomUUID(), "Продукты"));
    }

    @Test
    void createsCategoriesInCurrentUsersWalletAndAllowsSameNameForDifferentTypes() {
        User user = registerAndLogin("student");

        Category expense = service.createCategory("  Переводы  ", CategoryType.EXPENSE);
        Category income = service.createCategory("Переводы", CategoryType.INCOME);

        assertEquals("Переводы", expense.getName());
        assertEquals(CategoryType.EXPENSE, expense.getType());
        assertEquals(CategoryType.INCOME, income.getType());
        assertNotEquals(expense.getId(), income.getId());
        assertEquals(List.of(expense, income), service.getCategories());
        assertEquals(
                List.of(expense, income),
                walletRepository.getOrCreate(user.getId()).getCategories());
    }

    @Test
    void rejectsDuplicateCategoryNameWithoutChangingList() {
        registerAndLogin("student");
        Category original = service.createCategory("Еда", CategoryType.EXPENSE);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.createCategory("  еДа  ", CategoryType.EXPENSE));
        assertEquals(List.of(original), service.getCategories());
    }

    @Test
    void preservesTransactionsAndBudgetWhenRenamingCategory() {
        User user = registerAndLogin("student");
        Category original = service.createCategory("Еда", CategoryType.EXPENSE);
        Wallet wallet = walletRepository.getOrCreate(user.getId());
        Transaction expense =
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.EXPENSE,
                        new BigDecimal("25.50"),
                        original,
                        LocalDateTime.of(2026, 11, 29, 12, 0),
                        "");
        wallet.addTransaction(expense);
        wallet.setBudget(new Budget(original, new BigDecimal("100.00")));

        Category renamed = service.renameCategory(original.getId(), "  Продукты  ");

        assertEquals(original.getId(), renamed.getId());
        assertEquals(original.getType(), renamed.getType());
        assertEquals("Продукты", renamed.getName());
        assertEquals(List.of(renamed), service.getCategories());
        assertEquals(List.of(expense), wallet.getHistory());
        assertEquals(renamed.getId(), expense.getCategoryId());
        Budget budget = wallet.getBudget(renamed.getId()).orElseThrow();
        assertEquals(renamed.getId(), budget.getCategoryId());
        assertAmount("100.00", budget.getLimit());
        assertAmount("25.50", budget.calculateSpent(wallet.getHistory()));
        assertAmount("74.50", budget.calculateRemaining(wallet.getHistory()));
        assertAmount("-25.50", wallet.getBalance());
    }

    @Test
    void retainsIndependentCategoriesWhenSwitchingUsers() {
        registerAndLogin("alice");
        Category aliceCategory = service.createCategory("Еда", CategoryType.EXPENSE);
        authenticationService.logout();
        registerAndLogin("bob");
        assertTrue(service.getCategories().isEmpty());
        Category bobCategory = service.createCategory("Еда", CategoryType.EXPENSE);

        authenticationService.logout();
        authenticationService.login("alice", password());

        assertEquals(List.of(aliceCategory), service.getCategories());
        assertNotEquals(aliceCategory.getId(), bobCategory.getId());
    }

    @Test
    void rejectsRenamingAnotherUsersCategory() {
        User alice = registerAndLogin("alice");
        Category aliceCategory = service.createCategory("Еда", CategoryType.EXPENSE);
        authenticationService.logout();
        registerAndLogin("bob");
        Category bobCategory = service.createCategory("Такси", CategoryType.EXPENSE);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.renameCategory(aliceCategory.getId(), "Продукты"));
        assertEquals(List.of(bobCategory), service.getCategories());
        assertEquals(
                List.of(aliceCategory),
                walletRepository.getOrCreate(alice.getId()).getCategories());
    }

    @Test
    void rejectsAllCategoryOperationsAfterLogout() {
        registerAndLogin("student");
        Category category = service.createCategory("Еда", CategoryType.EXPENSE);
        authenticationService.logout();

        assertThrows(
                IllegalStateException.class,
                () -> service.createCategory("Такси", CategoryType.EXPENSE));
        assertThrows(IllegalStateException.class, () -> service.getCategories());
        assertThrows(
                IllegalStateException.class,
                () -> service.renameCategory(category.getId(), "Продукты"));
    }

    @Test
    void sharesWalletStateBetweenCategoryServiceInstances() {
        registerAndLogin("student");
        Category original = service.createCategory("Еда", CategoryType.EXPENSE);
        CategoryService anotherService =
                new CategoryService(authenticationService, walletRepository);
        assertEquals(List.of(original), anotherService.getCategories());

        Category renamed = anotherService.renameCategory(original.getId(), "Продукты");

        assertEquals(List.of(renamed), service.getCategories());
    }

    @Test
    void rejectsInvalidNewCategoryWithoutChangingWallet() {
        registerAndLogin("student");
        Category original = service.createCategory("Еда", CategoryType.EXPENSE);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.createCategory(" ", CategoryType.EXPENSE));
        assertEquals(List.of(original), service.getCategories());
    }

    private User registerAndLogin(String login) {
        authenticationService.register(login, password());
        return authenticationService.login(login, password());
    }

    private char[] password() {
        return "study-password".toCharArray();
    }

    private void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
        assertEquals(2, actual.scale());
    }
}
