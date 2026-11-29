package com.personalfinance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class FinanceServiceTest {
    private final AuthenticationService authenticationService =
            new AuthenticationService(new InMemoryUserRepository(), new PasswordHasher());
    private final WalletRepository walletRepository = new InMemoryWalletRepository();
    private final CategoryService categoryService =
            new CategoryService(authenticationService, walletRepository);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
    private final FinanceService service =
            new FinanceService(authenticationService, walletRepository, clock);
    private final LocalDateTime occurredAt = LocalDateTime.of(2026, 11, 29, 12, 0);

    @Test
    void addsIncomeToCurrentUsersWallet() {
        User user = registerAndLogin("student");
        Category category = categoryService.createCategory("Зарплата", CategoryType.INCOME);

        Transaction transaction =
                service.addIncome(category.getId(), new BigDecimal("100.5"), "  Оплата труда  ");

        Wallet wallet = walletRepository.getOrCreate(user.getId());
        assertEquals(TransactionType.INCOME, transaction.getType());
        assertEquals(category.getId(), transaction.getCategoryId());
        assertEquals(occurredAt, transaction.getOccurredAt());
        assertEquals("Оплата труда", transaction.getDescription());
        assertAmount("100.50", transaction.getAmount());
        assertEquals(List.of(transaction), wallet.getHistory());
        assertAmount("100.50", wallet.getTotalIncome());
        assertAmount("0.00", wallet.getTotalExpenses());
        assertAmount("100.50", wallet.getBalance());
    }

    @Test
    void addsExpenseAndAllowsNegativeBalance() {
        User user = registerAndLogin("student");
        Category category = categoryService.createCategory("Еда", CategoryType.EXPENSE);

        Transaction transaction =
                service.addExpense(category.getId(), new BigDecimal("25.5"), null);

        Wallet wallet = walletRepository.getOrCreate(user.getId());
        assertEquals(TransactionType.EXPENSE, transaction.getType());
        assertEquals(category.getId(), transaction.getCategoryId());
        assertEquals(occurredAt, transaction.getOccurredAt());
        assertEquals("", transaction.getDescription());
        assertAmount("25.50", transaction.getAmount());
        assertEquals(List.of(transaction), wallet.getHistory());
        assertAmount("0.00", wallet.getTotalIncome());
        assertAmount("25.50", wallet.getTotalExpenses());
        assertAmount("-25.50", wallet.getBalance());
    }

    @Test
    void assignsDifferentIdentifiersToOtherwiseIdenticalOperations() {
        User user = registerAndLogin("student");
        Category category = categoryService.createCategory("Бонус", CategoryType.INCOME);

        Transaction first = service.addIncome(category.getId(), new BigDecimal("10.00"), "Бонус");
        Transaction second = service.addIncome(category.getId(), new BigDecimal("10.00"), "Бонус");

        Wallet wallet = walletRepository.getOrCreate(user.getId());
        assertNotEquals(first.getId(), second.getId());
        assertEquals(List.of(first, second), wallet.getHistory());
        assertAmount("20.00", wallet.getBalance());
    }

    @ParameterizedTest
    @CsvSource(
            value = {
                "INCOME, null", "INCOME, 0", "INCOME, -0.01", "INCOME, 12.345",
                "EXPENSE, null", "EXPENSE, 0", "EXPENSE, -0.01", "EXPENSE, 12.345"
            },
            nullValues = "null")
    void rejectsInvalidAmountsWithoutChangingHistory(TransactionType type, String input) {
        User user = registerAndLogin("student");
        Category category = categoryService.createCategory("Категория", type.getCategoryType());
        Transaction existing = addTransaction(type, category.getId(), new BigDecimal("10.00"));
        BigDecimal amount = input == null ? null : new BigDecimal(input);

        assertThrows(
                IllegalArgumentException.class,
                () -> addTransaction(type, category.getId(), amount));
        assertEquals(List.of(existing), walletRepository.getOrCreate(user.getId()).getHistory());
    }

    @ParameterizedTest
    @CsvSource({"INCOME, EXPENSE", "EXPENSE, INCOME"})
    void rejectsCategoryWithDifferentTypeWithoutAddingOperation(
            TransactionType type, CategoryType categoryType) {
        User user = registerAndLogin("student");
        Category category = categoryService.createCategory("Категория", categoryType);

        assertThrows(
                IllegalArgumentException.class,
                () -> addTransaction(type, category.getId(), new BigDecimal("10.00")));
        assertTrue(walletRepository.getOrCreate(user.getId()).getHistory().isEmpty());
    }

    @ParameterizedTest
    @EnumSource(TransactionType.class)
    void rejectsUnknownCategoryWithoutAddingOperation(TransactionType type) {
        User user = registerAndLogin("student");

        assertThrows(
                IllegalArgumentException.class,
                () -> addTransaction(type, UUID.randomUUID(), new BigDecimal("10.00")));
        assertTrue(walletRepository.getOrCreate(user.getId()).getHistory().isEmpty());
    }

    @Test
    void rejectsMissingCategoryIdentifier() {
        User user = registerAndLogin("student");
        categoryService.createCategory("Зарплата", CategoryType.INCOME);
        categoryService.createCategory("Еда", CategoryType.EXPENSE);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.addIncome(null, new BigDecimal("10.00"), ""));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.addExpense(null, new BigDecimal("10.00"), ""));
        assertTrue(walletRepository.getOrCreate(user.getId()).getHistory().isEmpty());
    }

    @Test
    void rejectsOperationsWithoutAuthentication() {
        assertThrows(
                IllegalStateException.class,
                () -> service.addIncome(UUID.randomUUID(), new BigDecimal("10.00"), ""));
        assertThrows(
                IllegalStateException.class,
                () -> service.addExpense(UUID.randomUUID(), new BigDecimal("10.00"), ""));
        assertThrows(IllegalStateException.class, () -> service.getHistory());
        assertThrows(IllegalStateException.class, () -> service.getBalance());
    }

    @Test
    void rejectsOperationsAfterLogoutWithoutChangingHistory() {
        User user = registerAndLogin("student");
        Category income = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category expense = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Transaction existing = service.addIncome(income.getId(), new BigDecimal("10.00"), "");
        authenticationService.logout();

        assertThrows(
                IllegalStateException.class,
                () -> service.addIncome(income.getId(), new BigDecimal("10.00"), ""));
        assertThrows(
                IllegalStateException.class,
                () -> service.addExpense(expense.getId(), new BigDecimal("10.00"), ""));
        assertThrows(IllegalStateException.class, () -> service.getHistory());
        assertThrows(IllegalStateException.class, () -> service.getBalance());
        assertEquals(List.of(existing), walletRepository.getOrCreate(user.getId()).getHistory());
    }

    @ParameterizedTest
    @EnumSource(TransactionType.class)
    void rejectsAnotherUsersCategory(TransactionType type) {
        User alice = registerAndLogin("alice");
        Category aliceCategory =
                categoryService.createCategory("Категория", type.getCategoryType());
        authenticationService.logout();
        User bob = registerAndLogin("bob");
        categoryService.createCategory("Категория", type.getCategoryType());

        assertThrows(
                IllegalArgumentException.class,
                () -> addTransaction(type, aliceCategory.getId(), new BigDecimal("10.00")));
        assertTrue(walletRepository.getOrCreate(alice.getId()).getHistory().isEmpty());
        assertTrue(walletRepository.getOrCreate(bob.getId()).getHistory().isEmpty());
    }

    @Test
    void keepsOperationsIndependentWhenSwitchingUsers() {
        User alice = registerAndLogin("alice");
        Category aliceIncome = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category aliceExpense = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Transaction firstIncome =
                service.addIncome(aliceIncome.getId(), new BigDecimal("100.00"), "");
        Transaction firstExpense =
                service.addExpense(aliceExpense.getId(), new BigDecimal("20.00"), "");
        authenticationService.logout();
        User bob = registerAndLogin("bob");
        Category bobIncome = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Transaction secondIncome =
                service.addIncome(bobIncome.getId(), new BigDecimal("50.00"), "");
        assertEquals(List.of(secondIncome), service.getHistory());
        assertAmount("50.00", service.getBalance());
        authenticationService.logout();
        authenticationService.login("alice", password());

        Transaction anotherExpense =
                service.addExpense(aliceExpense.getId(), new BigDecimal("5.00"), "");

        Wallet aliceWallet = walletRepository.getOrCreate(alice.getId());
        Wallet bobWallet = walletRepository.getOrCreate(bob.getId());
        assertEquals(List.of(firstIncome, firstExpense, anotherExpense), aliceWallet.getHistory());
        assertEquals(List.of(firstIncome, firstExpense, anotherExpense), service.getHistory());
        assertAmount("75.00", service.getBalance());
        assertEquals(List.of(secondIncome), bobWallet.getHistory());
        assertAmount("75.00", aliceWallet.getBalance());
        assertAmount("50.00", bobWallet.getBalance());
    }

    @Test
    void returnsZeroBalanceAndEmptyHistoryForNewUser() {
        registerAndLogin("student");

        assertTrue(service.getHistory().isEmpty());
        assertAmount("0.00", service.getBalance());
    }

    @Test
    void returnsProtectedHistorySnapshotAndCurrentBalance() {
        registerAndLogin("student");
        Category income = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category expense = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Transaction first = service.addIncome(income.getId(), new BigDecimal("100.50"), "");
        List<Transaction> snapshot = service.getHistory();

        Transaction second = service.addExpense(expense.getId(), new BigDecimal("30.00"), "");

        assertEquals(List.of(first), snapshot);
        assertEquals(List.of(first, second), service.getHistory());
        assertThrows(UnsupportedOperationException.class, () -> service.getHistory().clear());
        assertAmount("70.50", service.getBalance());
    }

    private Transaction addTransaction(TransactionType type, UUID categoryId, BigDecimal amount) {
        return switch (type) {
            case INCOME -> service.addIncome(categoryId, amount, "");
            case EXPENSE -> service.addExpense(categoryId, amount, "");
        };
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
