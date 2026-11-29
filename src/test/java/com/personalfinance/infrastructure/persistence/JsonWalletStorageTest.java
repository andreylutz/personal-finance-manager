package com.personalfinance.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalfinance.domain.model.Budget;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.TransactionType;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.repository.WalletStorage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class JsonWalletStorageTest {
    @TempDir Path directory;

    private final ObjectMapper json = new ObjectMapper();
    private final UUID userId = UUID.randomUUID();
    private final UUID salaryId = UUID.randomUUID();
    private final UUID foodId = UUID.randomUUID();
    private final UUID taxiId = UUID.randomUUID();
    private final LocalDateTime occurredAt = LocalDateTime.parse("2026-11-29T12:34:56.123456789");

    @Test
    void restoresCategoriesTransactionsBudgetsAndExactAmounts() throws IOException {
        Wallet source = sampleWallet();
        WalletStorage storage = new JsonWalletStorage(directory);

        storage.save(userId, source);
        Wallet loaded = new JsonWalletStorage(directory).load(userId).orElseThrow();

        assertEquals(3, loaded.getCategories().size());
        assertEquals(salaryId, loaded.getCategories().get(0).getId());
        assertEquals(foodId, loaded.getCategories().get(1).getId());
        assertEquals("Продукты", loaded.findCategory(foodId).orElseThrow().getName());
        assertEquals(CategoryType.EXPENSE, loaded.findCategory(foodId).orElseThrow().getType());
        assertEquals(2, loaded.getHistory().size());
        for (int index = 0; index < source.getHistory().size(); index++) {
            Transaction original = source.getHistory().get(index);
            Transaction restored = loaded.getHistory().get(index);
            assertEquals(original.getId(), restored.getId());
            assertEquals(original.getType(), restored.getType());
            assertEquals(original.getCategoryId(), restored.getCategoryId());
            assertEquals(original.getOccurredAt(), restored.getOccurredAt());
            assertEquals(original.getDescription(), restored.getDescription());
            assertAmount(original.getAmount().toPlainString(), restored.getAmount());
        }
        assertAmount("1000.10", loaded.getTotalIncome());
        assertAmount("100.20", loaded.getTotalExpenses());
        assertAmount("899.90", loaded.getBalance());
        assertAmount("100.00", loaded.getBudget(foodId).orElseThrow().getLimit());
        assertAmount(
                "-0.20",
                loaded.getBudget(foodId).orElseThrow().calculateRemaining(loaded.getHistory()));
        assertAmount("0.00", loaded.getBudget(taxiId).orElseThrow().getLimit());
        String content = Files.readString(walletPath(userId), StandardCharsets.UTF_8);
        assertFalse(content.contains("\"balance\""));
        assertEquals(userId.toString(), json.readTree(content).get("userId").textValue());
        assertEquals(1, json.readTree(content).get("formatVersion").intValue());
    }

    @Test
    void missingWalletReturnsEmptyWithoutCreatingDirectories() {
        assertTrue(new JsonWalletStorage(directory).load(userId).isEmpty());
        assertFalse(Files.exists(directory.resolve("wallets")));
    }

    @Test
    void emptyWalletRemainsPresentAfterSaving() {
        WalletStorage storage = new JsonWalletStorage(directory);

        storage.save(userId, new Wallet());
        Wallet loaded = storage.load(userId).orElseThrow();

        assertTrue(loaded.getCategories().isEmpty());
        assertTrue(loaded.getHistory().isEmpty());
        assertTrue(loaded.getBudgets().isEmpty());
        assertAmount("0.00", loaded.getBalance());
    }

    @Test
    void keepsFilesAndLoadedWalletsIndependentForDifferentUsers() {
        UUID anotherUserId = UUID.randomUUID();
        Wallet anotherWallet = new Wallet();
        Category category =
                new Category(taxiId, "Такси второго пользователя", CategoryType.EXPENSE);
        anotherWallet.addCategory(category);
        anotherWallet.addTransaction(
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.EXPENSE,
                        new BigDecimal("10"),
                        category,
                        occurredAt,
                        ""));
        WalletStorage storage = new JsonWalletStorage(directory);
        storage.save(userId, sampleWallet());
        storage.save(anotherUserId, anotherWallet);

        Wallet loaded = storage.load(userId).orElseThrow();
        loaded.addTransaction(
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.EXPENSE,
                        new BigDecimal("1"),
                        loaded.findCategory(foodId).orElseThrow(),
                        occurredAt,
                        ""));

        assertAmount("898.90", loaded.getBalance());
        assertAmount("899.90", storage.load(userId).orElseThrow().getBalance());
        assertAmount("-10.00", storage.load(anotherUserId).orElseThrow().getBalance());
    }

    @Test
    void rejectsWalletFileContainingAnotherOwner() throws IOException {
        UUID anotherUserId = UUID.randomUUID();
        WalletStorage storage = new JsonWalletStorage(directory);
        storage.save(userId, sampleWallet());
        Files.copy(walletPath(userId), walletPath(anotherUserId));

        assertThrows(PersistenceException.class, () -> storage.load(anotherUserId));
        assertAmount("899.90", storage.load(userId).orElseThrow().getBalance());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{"})
    void rejectsInvalidDocumentWithoutReplacingItWithEmptyWallet(String content)
            throws IOException {
        Files.createDirectories(walletPath(userId).getParent());
        Files.writeString(walletPath(userId), content, StandardCharsets.UTF_8);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));

        assertEquals(content, Files.readString(walletPath(userId), StandardCharsets.UTF_8));
    }

    @ParameterizedTest
    @ValueSource(strings = {"categories", "budgets"})
    void rejectsMissingRequiredRootField(String field) throws IOException {
        ObjectNode document = savedDocument();
        document.remove(field);
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"categories"})
    void rejectsNullEntriesInCollections(String collection) throws IOException {
        ObjectNode document = savedDocument();
        ((ArrayNode) document.get(collection)).addNull();
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {"type|\"UNKNOWN\""})
    void rejectsInvalidCategory(String field, String value) throws IOException {
        ObjectNode document = savedDocument();
        ((ObjectNode) document.get("categories").get(1)).set(field, json.readTree(value));
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "name"})
    void rejectsDuplicateCategoryIdentifiersOrNames(String field) throws IOException {
        ObjectNode document = savedDocument();
        ArrayNode categories = (ArrayNode) document.get("categories");
        ObjectNode taxi = (ObjectNode) categories.get(2);
        taxi.set(field, categories.get(1).get(field));
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "amount|0",
                "amount|-1",
                "amount|1.234",
                "categoryId|\"00000000-0000-0000-0000-000000000000\"",
                "occurredAt|\"2026-02-30T12:00:00\""
            })
    void rejectsInvalidTransactionFields(String field, String value) throws IOException {
        ObjectNode document = savedDocument();
        ((ObjectNode) document.get("transactions").get(1)).set(field, json.readTree(value));
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    @Test
    void rejectsDuplicateTransactionIdentifier() throws IOException {
        ObjectNode document = savedDocument();
        ArrayNode transactions = (ArrayNode) document.get("transactions");
        ((ObjectNode) transactions.get(1)).set("id", transactions.get(0).get("id"));
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {"limit|-1", "categoryId|\"00000000-0000-0000-0000-000000000000\""})
    void rejectsInvalidBudgetFields(String field, String value) throws IOException {
        ObjectNode document = savedDocument();
        ((ObjectNode) document.get("budgets").get(0)).set(field, json.readTree(value));
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    @Test
    void rejectsBudgetForIncomeCategory() throws IOException {
        ObjectNode document = savedDocument();
        ((ObjectNode) document.get("budgets").get(0)).put("categoryId", salaryId.toString());
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    @Test
    void rejectsDuplicateBudgetInsteadOfOverwritingItsLimit() throws IOException {
        ObjectNode document = savedDocument();
        ArrayNode budgets = (ArrayNode) document.get("budgets");
        budgets.add(budgets.get(0).deepCopy());
        writeDocument(document);

        assertThrows(
                PersistenceException.class, () -> new JsonWalletStorage(directory).load(userId));
    }

    private ObjectNode savedDocument() throws IOException {
        new JsonWalletStorage(directory).save(userId, sampleWallet());
        return (ObjectNode) json.readTree(walletPath(userId).toFile());
    }

    private void writeDocument(ObjectNode document) throws IOException {
        Files.writeString(
                walletPath(userId), json.writeValueAsString(document), StandardCharsets.UTF_8);
    }

    private Path walletPath(UUID ownerId) {
        return directory.resolve("wallets").resolve(ownerId + ".json");
    }

    private Wallet sampleWallet() {
        Wallet wallet = new Wallet();
        Category salary = new Category(salaryId, "Зарплата", CategoryType.INCOME);
        Category food = new Category(foodId, "Еда", CategoryType.EXPENSE);
        Category taxi = new Category(taxiId, "Такси", CategoryType.EXPENSE);
        wallet.addCategory(salary);
        wallet.addCategory(food);
        wallet.addCategory(taxi);
        wallet.addTransaction(
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.INCOME,
                        new BigDecimal("1000.10"),
                        salary,
                        occurredAt,
                        "Оплата труда"));
        wallet.addTransaction(
                new Transaction(
                        UUID.randomUUID(),
                        TransactionType.EXPENSE,
                        new BigDecimal("100.20"),
                        food,
                        occurredAt,
                        "Покупка \"чай\"\\кофе\nНовая строка"));
        wallet.setBudget(new Budget(food, new BigDecimal("100")));
        wallet.setBudget(new Budget(taxi, BigDecimal.ZERO));
        wallet.renameCategory(foodId, "Продукты");
        return wallet;
    }

    private void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
        assertEquals(2, actual.scale());
    }
}
