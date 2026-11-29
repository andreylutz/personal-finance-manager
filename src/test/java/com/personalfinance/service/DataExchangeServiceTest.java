package com.personalfinance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.infrastructure.persistence.JsonFinancialDataStorage;
import com.personalfinance.infrastructure.persistence.JsonWalletStorage;
import com.personalfinance.infrastructure.persistence.PersistenceException;
import com.personalfinance.infrastructure.persistence.PersistentWalletRepository;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.security.PasswordHasher;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DataExchangeServiceTest {
    @TempDir Path directory;
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final AuthenticationService authentication =
            new AuthenticationService(users, new PasswordHasher());
    private final ObjectMapper json = new ObjectMapper();
    private WalletRepository wallets;
    private DataExchangeService exchange;
    private FinanceService finances;
    private TransferService transfers;
    private User alice;
    private User bob;
    private Category salary;
    private Category food;
    private Path export;

    @BeforeEach
    void setUp() {
        Path privateDirectory = directory.resolve("data");
        wallets = new PersistentWalletRepository(new JsonWalletStorage(privateDirectory));
        exchange =
                new DataExchangeService(
                        authentication, wallets, new JsonFinancialDataStorage(privateDirectory));
        finances = new FinanceService(authentication, wallets, Clock.systemUTC());
        transfers = new TransferService(authentication, users, wallets, Clock.systemUTC());
        alice = authentication.register("alice", "secret-alice".toCharArray());
        bob = authentication.register("bob", "secret-bob".toCharArray());
        authentication.login("alice", "secret-alice".toCharArray());
        CategoryService categories = new CategoryService(authentication, wallets);
        salary = categories.createCategory("Зарплата", CategoryType.INCOME);
        food = categories.createCategory("Еда", CategoryType.EXPENSE);
        finances.addIncome(salary.getId(), new BigDecimal("100"), "Работа");
        wallets.save(alice.getId(), wallet());
        export = directory.resolve("exports/alice.json");
    }

    @Test
    void exportsSummaryAndWalletWithoutCredentials() throws IOException {
        exchange.exportData(export);
        ObjectNode data = (ObjectNode) json.readTree(Files.readString(export));

        assertEquals(0, new BigDecimal("100.00").compareTo(data.get("totalIncome").decimalValue()));
        assertEquals(2, data.path("wallet").path("categories").size());
        assertEquals(alice.getId().toString(), data.path("wallet").path("userId").asText());
        String content = Files.readString(export);
        for (String secret :
                new String[] {
                    "secret-alice", "password", "saltBase64", "hashBase64", "iterations"
                }) {
            assertFalse(content.contains(secret));
        }
    }

    @Test
    void replacesWalletAfterValidationAndRepeatedImportDoesNotDuplicateTransactions() {
        exchange.exportData(export);
        finances.addExpense(food.getId(), new BigDecimal("10"), "");
        ImportPreview preview = exchange.previewImport(export);
        assertEquals(2, preview.getCategoryCount());
        assertEquals(1, preview.getTransactionCount());
        assertEquals(new BigDecimal("90.00"), wallet().getBalance());

        exchange.applyImport(preview);
        exchange.applyImport(exchange.previewImport(export));

        assertEquals(new BigDecimal("100.00"), wallet().getBalance());
        assertEquals(1, wallet().getHistory().size());
        assertEquals(
                new BigDecimal("100.00"),
                new JsonWalletStorage(directory.resolve("data"))
                        .load(alice.getId())
                        .orElseThrow()
                        .getBalance());
    }

    @ParameterizedTest
    @ValueSource(strings = {"duplicate", "negative", "category", "totals", "json"})
    void rejectsInvalidImportWithoutChangingCurrentWalletOrSavedFile(String defect)
            throws IOException {
        exchange.exportData(export);
        Path stored = directory.resolve("data/wallets").resolve(alice.getId() + ".json");
        String original = Files.readString(stored);
        ObjectNode data = (ObjectNode) json.readTree(Files.readString(export));
        ArrayNode transactions = (ArrayNode) data.path("wallet").path("transactions");
        ObjectNode first = (ObjectNode) transactions.get(0);
        switch (defect) {
            case "duplicate" -> transactions.add(first.deepCopy());
            case "negative" -> first.put("amount", -1);
            case "category" -> first.put("categoryId", java.util.UUID.randomUUID().toString());
            case "totals" -> data.put("balance", 999);
            case "json" -> {}
            default -> throw new IllegalArgumentException("Неизвестный дефект теста.");
        }
        Files.writeString(
                export, defect.equals("json") ? "{broken" : json.writeValueAsString(data));

        assertThrows(PersistenceException.class, () -> exchange.previewImport(export));

        assertEquals(new BigDecimal("100.00"), wallet().getBalance());
        assertEquals(original, Files.readString(stored));
    }

    @Test
    void rejectsAnotherOwnersFileAndPreviouslyPreparedPreview() {
        exchange.exportData(export);
        ImportPreview preview = exchange.previewImport(export);
        authentication.logout();
        authentication.login("bob", "secret-bob".toCharArray());

        assertThrows(PersistenceException.class, () -> exchange.previewImport(export));
        assertThrows(IllegalArgumentException.class, () -> exchange.applyImport(preview));
        assertTrue(wallets.getOrCreate(bob.getId()).getHistory().isEmpty());
    }

    @Test
    void refusesImportThatWouldUndoTransferAndRechecksAfterPreview() {
        exchange.exportData(export);
        ImportPreview preview = exchange.previewImport(export);
        transfers.transfer("bob", new BigDecimal("20"));

        assertThrows(IllegalArgumentException.class, () -> exchange.previewImport(export));
        assertThrows(IllegalArgumentException.class, () -> exchange.applyImport(preview));
        assertEquals(new BigDecimal("80.00"), wallet().getBalance());
        assertEquals(new BigDecimal("20.00"), wallets.getOrCreate(bob.getId()).getBalance());
    }

    @Test
    void refusesChangingLinkedTransferButAllowsRestoringOtherOperations() throws IOException {
        transfers.transfer("bob", new BigDecimal("20"));
        exchange.exportData(export);
        String valid = Files.readString(export);
        ObjectNode data = (ObjectNode) json.readTree(valid);
        ((ObjectNode) data.path("wallet").path("transactions").get(1)).put("amount", 21);
        data.put("totalExpenses", 21);
        data.put("balance", 79);
        Files.writeString(export, json.writeValueAsString(data));

        assertThrows(IllegalArgumentException.class, () -> exchange.previewImport(export));

        Files.writeString(export, valid);
        finances.addExpense(food.getId(), new BigDecimal("3"), "");
        exchange.applyImport(exchange.previewImport(export));
        assertEquals(new BigDecimal("80.00"), wallet().getBalance());
        assertEquals(2, wallet().getHistory().size());
        assertEquals(new BigDecimal("20.00"), wallets.getOrCreate(bob.getId()).getBalance());
    }

    @Test
    void refusesOverwritingExistingExportAndInternalFilesIncludingDirectoryAlias()
            throws IOException {
        exchange.exportData(export);
        String original = Files.readString(export);
        Path privateRoot = directory.resolve("data");
        Path alias = directory.resolve("alias");
        Files.createSymbolicLink(alias, privateRoot);

        assertThrows(IllegalArgumentException.class, () -> exchange.exportData(export));
        assertThrows(
                IllegalArgumentException.class,
                () -> exchange.exportData(privateRoot.resolve("users.json")));
        assertThrows(
                IllegalArgumentException.class,
                () -> exchange.exportData(alias.resolve("users.json")));
        assertEquals(original, Files.readString(export));
        assertFalse(Files.exists(privateRoot.resolve("users.json")));
    }

    @Test
    void importUsesValidatedSnapshotEvenIfFileChangesBeforeConfirmation() throws IOException {
        exchange.exportData(export);
        ImportPreview preview = exchange.previewImport(export);
        Files.writeString(export, "{corrupted-after-preview");
        finances.addExpense(food.getId(), new BigDecimal("3"), "");

        exchange.applyImport(preview);

        assertEquals(new BigDecimal("100.00"), wallet().getBalance());
    }

    private Wallet wallet() {
        return wallets.getOrCreate(alice.getId());
    }
}
