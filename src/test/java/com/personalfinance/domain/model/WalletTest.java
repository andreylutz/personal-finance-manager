package com.personalfinance.domain.model;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WalletTest {
    private final Category salary =
            new Category(UUID.randomUUID(), "Зарплата", CategoryType.INCOME);
    private final Category food = new Category(UUID.randomUUID(), "Еда", CategoryType.EXPENSE);
    private final LocalDateTime date = LocalDateTime.of(2026, 11, 29, 12, 0);

    @Test
    void emptyWalletHasZeroBalance() {
        Wallet wallet = new Wallet();
        amount("0.00", wallet.getBalance());
        assertTrue(wallet.getHistory().isEmpty());
        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void calculatesTotalsFromHistory() {
        Wallet wallet = wallet();
        wallet.addTransaction(transaction(TransactionType.INCOME, "100.10"));
        wallet.addTransaction(transaction(TransactionType.INCOME, "200.20"));
        wallet.addTransaction(transaction(TransactionType.EXPENSE, "50.05"));
        amount("300.30", wallet.getTotalIncome());
        amount("50.05", wallet.getTotalExpenses());
        amount("250.25", wallet.getBalance());
    }

    @Test
    void rejectsDuplicateTransactionIdentifier() {
        Wallet wallet = wallet();
        Transaction operation = transaction(TransactionType.INCOME, "10");
        wallet.addTransaction(operation);
        assertThrows(IllegalArgumentException.class, () -> wallet.addTransaction(operation));
        assertEquals(1, wallet.getHistory().size());
    }

    @Test
    void rejectsUnknownOrMismatchedCategory() {
        Wallet wallet = wallet();
        Category unknown = new Category(UUID.randomUUID(), "Нет", CategoryType.EXPENSE);
        Category wrongType = new Category(salary.getId(), "Подмена", CategoryType.EXPENSE);
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        wallet.addTransaction(
                                new Transaction(
                                        UUID.randomUUID(),
                                        TransactionType.EXPENSE,
                                        BigDecimal.ONE,
                                        unknown,
                                        date,
                                        "")));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        wallet.addTransaction(
                                new Transaction(
                                        UUID.randomUUID(),
                                        TransactionType.EXPENSE,
                                        BigDecimal.ONE,
                                        wrongType,
                                        date,
                                        "")));
        assertTrue(wallet.getHistory().isEmpty());
    }

    @Test
    void exposesOnlyUnmodifiableSnapshots() {
        Wallet wallet = wallet();
        wallet.setBudget(new Budget(food, new BigDecimal("100")));
        List<Budget> budgets = wallet.getBudgets();
        List<Transaction> history = wallet.getHistory();
        wallet.setBudget(new Budget(food, new BigDecimal("50")));
        wallet.addTransaction(transaction(TransactionType.EXPENSE, "10"));
        amount("100.00", budgets.get(0).getLimit());
        assertTrue(history.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> budgets.clear());
        assertThrows(UnsupportedOperationException.class, () -> wallet.getHistory().clear());
        assertThrows(UnsupportedOperationException.class, () -> wallet.getCategories().clear());
    }

    @Test
    void renamingPreservesIdentityBudgetAndHistory() {
        Wallet wallet = wallet();
        wallet.setBudget(new Budget(food, new BigDecimal("100")));
        wallet.addTransaction(transaction(TransactionType.EXPENSE, "30"));
        wallet.renameCategory(food.getId(), "Продукты");
        assertEquals("Продукты", wallet.findCategory(food.getId()).orElseThrow().getName());
        assertEquals(food.getId(), wallet.getHistory().get(0).getCategoryId());
        amount(
                "70.00",
                wallet.getBudget(food.getId())
                        .orElseThrow()
                        .calculateRemaining(wallet.getHistory()));
    }

    @Test
    void validatesCategoryUniquenessWithinType() {
        Wallet wallet = wallet();
        assertThrows(IllegalArgumentException.class, () -> wallet.addCategory(food));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        wallet.addCategory(
                                new Category(UUID.randomUUID(), " еда ", CategoryType.EXPENSE)));
        wallet.addCategory(new Category(UUID.randomUUID(), "Еда", CategoryType.INCOME));
        assertEquals(3, wallet.getCategories().size());
    }

    @Test
    void rejectsBudgetForUnknownOrIncomeCategory() {
        Wallet wallet = wallet();
        Category unknown = new Category(UUID.randomUUID(), "Нет", CategoryType.EXPENSE);
        Category disguisedIncome = new Category(salary.getId(), "Подмена", CategoryType.EXPENSE);
        assertThrows(
                IllegalArgumentException.class,
                () -> wallet.setBudget(new Budget(unknown, BigDecimal.ZERO)));
        assertThrows(
                IllegalArgumentException.class,
                () -> wallet.setBudget(new Budget(disguisedIncome, BigDecimal.ZERO)));
        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void copyCanChangeWithoutAffectingOriginal() {
        Wallet original = wallet();
        original.addTransaction(transaction(TransactionType.INCOME, "100"));
        original.addTransaction(transaction(TransactionType.EXPENSE, "25"));
        original.setBudget(new Budget(food, new BigDecimal("50")));
        Wallet copy = original.copy();
        copy.addTransaction(transaction(TransactionType.EXPENSE, "5"));
        copy.renameCategory(food.getId(), "Продукты");
        amount("75.00", original.getBalance());
        amount("70.00", copy.getBalance());
        assertEquals("Еда", original.findCategory(food.getId()).orElseThrow().getName());
        assertEquals(2, original.getHistory().size());
    }

    @Test
    void allowsOverspendingWithoutAcceptingNegativeInput() {
        Wallet wallet = wallet();
        wallet.setBudget(new Budget(food, new BigDecimal("100")));
        wallet.addTransaction(transaction(TransactionType.EXPENSE, "120"));
        amount("-120.00", wallet.getBalance());
        amount(
                "-20.00",
                wallet.getBudget(food.getId())
                        .orElseThrow()
                        .calculateRemaining(wallet.getHistory()));
        assertThrows(
                IllegalArgumentException.class, () -> transaction(TransactionType.EXPENSE, "-1"));
    }

    private Wallet wallet() {
        Wallet wallet = new Wallet();
        wallet.addCategory(salary);
        wallet.addCategory(food);
        return wallet;
    }

    private Transaction transaction(TransactionType type, String value) {
        return new Transaction(
                UUID.randomUUID(),
                type,
                new BigDecimal(value),
                type == TransactionType.INCOME ? salary : food,
                date,
                "");
    }

    private void amount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
        assertEquals(2, actual.scale());
    }
}
