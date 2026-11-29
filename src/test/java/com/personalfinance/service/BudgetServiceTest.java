package com.personalfinance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.Budget;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.infrastructure.memory.InMemoryWalletRepository;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.security.PasswordHasher;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class BudgetServiceTest {
    private final AuthenticationService authenticationService =
            new AuthenticationService(new InMemoryUserRepository(), new PasswordHasher());
    private final WalletRepository walletRepository = new InMemoryWalletRepository();
    private final CategoryService categoryService =
            new CategoryService(authenticationService, walletRepository);
    private final FinanceService financeService =
            new FinanceService(
                    authenticationService,
                    walletRepository,
                    Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC));
    private final BudgetService service =
            new BudgetService(authenticationService, walletRepository);

    @Test
    void normalizesLimitAndCountsOnlyExpensesOfSelectedCategory() {
        User user = registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        financeService.addIncome(salary.getId(), new BigDecimal("1000.00"), "");
        financeService.addExpense(taxi.getId(), new BigDecimal("50.00"), "");
        financeService.addExpense(food.getId(), new BigDecimal("10.25"), "");

        Budget budget = service.setBudget(food.getId(), new BigDecimal("100.5"));

        assertEquals(food.getId(), budget.getCategoryId());
        assertAmount("100.50", budget.getLimit());
        assertAmount("100.50", service.getBudget(food.getId()).orElseThrow().getLimit());
        assertAmount("10.25", service.getSpentAmount(food.getId()).orElseThrow());
        assertAmount("90.25", service.getRemainingBudget(food.getId()).orElseThrow());
        assertAmount(
                "100.50",
                walletRepository
                        .getOrCreate(user.getId())
                        .getBudget(food.getId())
                        .orElseThrow()
                        .getLimit());
    }

    @Test
    void replacesLimitWithoutChangingHistoryOrBalance() {
        User user = registerAndLogin("student");
        Category category = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Transaction expense =
                financeService.addExpense(category.getId(), new BigDecimal("30.00"), "");
        assertTrue(service.getRemainingBudget(category.getId()).isEmpty());
        assertTrue(service.getSpentAmount(category.getId()).isEmpty());
        Budget original = service.setBudget(category.getId(), new BigDecimal("100.00"));
        assertAmount("70.00", service.getRemainingBudget(category.getId()).orElseThrow());

        service.setBudget(category.getId(), new BigDecimal("50.00"));

        assertAmount("50.00", service.getBudget(category.getId()).orElseThrow().getLimit());
        assertAmount("20.00", service.getRemainingBudget(category.getId()).orElseThrow());
        assertAmount("30.00", service.getSpentAmount(category.getId()).orElseThrow());
        assertAmount("100.00", original.getLimit());
        assertEquals(List.of(expense), walletRepository.getOrCreate(user.getId()).getHistory());
        assertAmount("-30.00", financeService.getBalance());
    }

    @ParameterizedTest
    @CsvSource({"80.00, 20.00", "100.00, 0.00", "120.00, -20.00"})
    void calculatesRemainingBudgetAfterNewExpense(String spent, String remaining) {
        registerAndLogin("student");
        Category category = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        service.setBudget(category.getId(), new BigDecimal("100.00"));

        financeService.addExpense(category.getId(), new BigDecimal(spent), "");

        assertAmount(spent, service.getSpentAmount(category.getId()).orElseThrow());
        assertAmount(remaining, service.getRemainingBudget(category.getId()).orElseThrow());
    }

    @Test
    void distinguishesMissingBudgetFromZeroLimit() {
        registerAndLogin("student");
        Category category = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        assertTrue(service.getBudget(category.getId()).isEmpty());
        assertTrue(service.getRemainingBudget(category.getId()).isEmpty());
        assertTrue(service.getSpentAmount(category.getId()).isEmpty());

        service.setBudget(category.getId(), BigDecimal.ZERO);

        assertAmount("0.00", service.getBudget(category.getId()).orElseThrow().getLimit());
        assertAmount("0.00", service.getRemainingBudget(category.getId()).orElseThrow());
        assertAmount("0.00", service.getSpentAmount(category.getId()).orElseThrow());
        financeService.addExpense(category.getId(), new BigDecimal("0.01"), "");
        assertAmount("0.01", service.getSpentAmount(category.getId()).orElseThrow());
        assertAmount("-0.01", service.getRemainingBudget(category.getId()).orElseThrow());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-1", "0.001"})
    void rejectsInvalidLimitWithoutReplacingExistingBudget(String input) {
        User user = registerAndLogin("student");
        Category category = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Transaction expense =
                financeService.addExpense(category.getId(), new BigDecimal("30.00"), "");
        service.setBudget(category.getId(), new BigDecimal("100.00"));
        BigDecimal limit = input == null ? null : new BigDecimal(input);

        assertThrows(
                IllegalArgumentException.class, () -> service.setBudget(category.getId(), limit));
        assertAmount("100.00", service.getBudget(category.getId()).orElseThrow().getLimit());
        assertAmount("70.00", service.getRemainingBudget(category.getId()).orElseThrow());
        assertEquals(List.of(expense), walletRepository.getOrCreate(user.getId()).getHistory());
    }

    @Test
    void rejectsBudgetForIncomeCategory() {
        registerAndLogin("student");
        Category category = categoryService.createCategory("Зарплата", CategoryType.INCOME);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.setBudget(category.getId(), new BigDecimal("100.00")));
        assertTrue(service.getBudget(category.getId()).isEmpty());
        assertTrue(service.getRemainingBudget(category.getId()).isEmpty());
        assertTrue(service.getSpentAmount(category.getId()).isEmpty());
    }

    @Test
    void rejectsUnknownCategoryForAllBudgetOperations() {
        registerAndLogin("student");
        UUID unknownId = UUID.randomUUID();

        assertThrows(
                IllegalArgumentException.class,
                () -> service.setBudget(unknownId, new BigDecimal("100.00")));
        assertThrows(IllegalArgumentException.class, () -> service.getBudget(unknownId));
        assertThrows(IllegalArgumentException.class, () -> service.getSpentAmount(unknownId));
        assertThrows(IllegalArgumentException.class, () -> service.getRemainingBudget(unknownId));
    }

    @Test
    void rejectsMissingCategoryIdentifierForAllBudgetOperations() {
        registerAndLogin("student");

        assertThrows(
                IllegalArgumentException.class,
                () -> service.setBudget(null, new BigDecimal("100.00")));
        assertThrows(IllegalArgumentException.class, () -> service.getBudget(null));
        assertThrows(IllegalArgumentException.class, () -> service.getSpentAmount(null));
        assertThrows(IllegalArgumentException.class, () -> service.getRemainingBudget(null));
    }

    @Test
    void rejectsAllBudgetOperationsWithoutAuthentication() {
        UUID categoryId = UUID.randomUUID();

        assertThrows(
                IllegalStateException.class,
                () -> service.setBudget(categoryId, new BigDecimal("100.00")));
        assertThrows(IllegalStateException.class, () -> service.getBudget(categoryId));
        assertThrows(IllegalStateException.class, () -> service.getSpentAmount(categoryId));
        assertThrows(IllegalStateException.class, () -> service.getRemainingBudget(categoryId));
    }

    @Test
    void rejectsAllBudgetOperationsAfterLogoutWithoutChangingBudget() {
        User user = registerAndLogin("student");
        Category category = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        service.setBudget(category.getId(), new BigDecimal("100.00"));
        authenticationService.logout();

        assertThrows(
                IllegalStateException.class,
                () -> service.setBudget(category.getId(), new BigDecimal("200.00")));
        assertThrows(IllegalStateException.class, () -> service.getBudget(category.getId()));
        assertThrows(IllegalStateException.class, () -> service.getSpentAmount(category.getId()));
        assertThrows(
                IllegalStateException.class, () -> service.getRemainingBudget(category.getId()));
        assertAmount(
                "100.00",
                walletRepository
                        .getOrCreate(user.getId())
                        .getBudget(category.getId())
                        .orElseThrow()
                        .getLimit());
    }

    @Test
    void rejectsAnotherUsersCategoryWithoutChangingBudgets() {
        User alice = registerAndLogin("alice");
        Category aliceCategory = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        service.setBudget(aliceCategory.getId(), new BigDecimal("100.00"));
        authenticationService.logout();
        User bob = registerAndLogin("bob");
        Category bobCategory = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        service.setBudget(bobCategory.getId(), new BigDecimal("200.00"));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.setBudget(aliceCategory.getId(), new BigDecimal("300.00")));
        assertThrows(
                IllegalArgumentException.class, () -> service.getBudget(aliceCategory.getId()));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.getSpentAmount(aliceCategory.getId()));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.getRemainingBudget(aliceCategory.getId()));
        Wallet aliceWallet = walletRepository.getOrCreate(alice.getId());
        Wallet bobWallet = walletRepository.getOrCreate(bob.getId());
        assertAmount(
                "100.00", aliceWallet.getBudget(aliceCategory.getId()).orElseThrow().getLimit());
        assertAmount("200.00", bobWallet.getBudget(bobCategory.getId()).orElseThrow().getLimit());
        assertTrue(bobWallet.getBudget(aliceCategory.getId()).isEmpty());
    }

    @Test
    void keepsBudgetsAndRemainingAmountsIndependentWhenSwitchingUsers() {
        registerAndLogin("alice");
        Category aliceCategory = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        service.setBudget(aliceCategory.getId(), new BigDecimal("100.00"));
        financeService.addExpense(aliceCategory.getId(), new BigDecimal("30.00"), "");
        authenticationService.logout();
        registerAndLogin("bob");
        Category bobCategory = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        service.setBudget(bobCategory.getId(), new BigDecimal("200.00"));
        financeService.addExpense(bobCategory.getId(), new BigDecimal("20.00"), "");
        assertAmount("180.00", service.getRemainingBudget(bobCategory.getId()).orElseThrow());
        assertAmount("20.00", service.getSpentAmount(bobCategory.getId()).orElseThrow());
        authenticationService.logout();

        authenticationService.login("alice", password());

        assertAmount("100.00", service.getBudget(aliceCategory.getId()).orElseThrow().getLimit());
        assertAmount("70.00", service.getRemainingBudget(aliceCategory.getId()).orElseThrow());
        assertAmount("30.00", service.getSpentAmount(aliceCategory.getId()).orElseThrow());
    }

    @Test
    void keepsBudgetAccessibleAfterCategoryRename() {
        registerAndLogin("student");
        Category original = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        service.setBudget(original.getId(), new BigDecimal("100.00"));
        financeService.addExpense(original.getId(), new BigDecimal("25.50"), "");

        Category renamed = categoryService.renameCategory(original.getId(), "Продукты");

        assertEquals(original.getId(), renamed.getId());
        assertAmount("100.00", service.getBudget(renamed.getId()).orElseThrow().getLimit());
        assertAmount("74.50", service.getRemainingBudget(renamed.getId()).orElseThrow());
        assertAmount("25.50", service.getSpentAmount(renamed.getId()).orElseThrow());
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
