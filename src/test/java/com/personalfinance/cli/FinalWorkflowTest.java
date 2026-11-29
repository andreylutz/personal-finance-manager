package com.personalfinance.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.persistence.JsonFinancialDataStorage;
import com.personalfinance.infrastructure.persistence.JsonUserStorage;
import com.personalfinance.infrastructure.persistence.JsonWalletStorage;
import com.personalfinance.infrastructure.persistence.PersistentUserRepository;
import com.personalfinance.infrastructure.persistence.PersistentWalletRepository;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.security.PasswordHasher;
import com.personalfinance.service.AlertService;
import com.personalfinance.service.AuthenticationService;
import com.personalfinance.service.BudgetService;
import com.personalfinance.service.CategoryService;
import com.personalfinance.service.DataExchangeService;
import com.personalfinance.service.FinanceService;
import com.personalfinance.service.ReportService;
import com.personalfinance.service.SessionService;
import com.personalfinance.service.TransferService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Scanner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FinalWorkflowTest {
    @TempDir Path directory;

    @Test
    void reproducesCustomerExampleAndCategoryDateSelectionThroughConsole() {
        String commands =
                """
                register
                student
                study-password
                login
                student
                study-password
                category add
                income
                Зарплата
                category add
                income
                Бонус
                category add
                expense
                Еда
                category add
                expense
                Развлечения
                category add
                expense
                Коммунальные услуги
                category add
                expense
                Такси
                """;
        commands +=
                operation("income add", 1, "20000")
                        + operation("income add", 1, "40000")
                        + operation("income add", 2, "3000")
                        + operation("expense add", 1, "300")
                        + operation("expense add", 1, "500")
                        + operation("expense add", 2, "3000")
                        + operation("expense add", 3, "3000")
                        + operation("expense add", 4, "1500")
                        + "budget set\n1\n4000\nbudget set\n2\n3000\nbudget set\n3\n2500\n"
                        + "report categories\nreport filter\n3,4\n2026-11-29\n2026-11-29\nexit\n";

        String output = runApplication(commands);

        assertFalse(output.contains("Ошибка"), output);
        assertTrue(output.contains("Общие доходы: 63000.00"));
        assertTrue(output.contains("Общие расходы: 8300.00"));
        assertTrue(output.contains("Баланс: 54700.00"));
        assertTrue(output.contains("Еда | Расход: 800.00 | Лимит: 4000.00 | Остаток: 3200.00"));
        assertTrue(
                output.contains("Развлечения | Расход: 3000.00 | Лимит: 3000.00 | Остаток: 0.00"));
        assertTrue(
                output.contains(
                        "Коммунальные услуги | Расход: 3000.00 | Лимит: 2500.00 | Остаток: -500.00"));
        assertTrue(output.contains("Расходы выборки: 3800.00"));
        assertTrue(
                output.contains(
                        "Предупреждение: Использовано не менее 80% бюджета категории «Развлечения»."));
        assertTrue(
                output.contains(
                        "Предупреждение: Превышен бюджет категории «Коммунальные услуги»."));
    }

    @Test
    void transfersExportsImportsAndRestartsBothUsersWithoutLosingLinkedHistory() {
        Path export = directory.resolve("alice.json");
        String first =
                runApplication(
                        "register\nalice\nstudy-password\nregister\nbob\nstudy-password\n"
                                + "login\nalice\nstudy-password\ncategory add\nincome\nЗарплата\n"
                                + "category add\nexpense\nЕда\n"
                                + operation("income add", 1, "100")
                                + "transfer\nbob\n20\nexport\n"
                                + export
                                + "\n"
                                + operation("expense add", 1, "5")
                                + "import\n"
                                + export
                                + "\nyes\nbalance\nhistory\nexit\n");

        assertFalse(first.contains("Ошибка"), first);
        assertTrue(first.contains("Кошелёк заменён проверенными данными."));
        assertTrue(first.contains("Баланс: 80.00"));
        String restarted = runApplication("login\nbob\nstudy-password\nhistory\nbalance\nexit\n");
        assertTrue(restarted.contains("Баланс: 20.00"));
        assertTrue(restarted.contains("Перевод от alice"));
        assertFalse(restarted.contains("Зарплата"));
        List<User> users = new JsonUserStorage(directory.resolve("data")).load();
        Wallet sender =
                new JsonWalletStorage(directory.resolve("data"))
                        .load(users.get(0).getId())
                        .orElseThrow();
        Wallet recipient =
                new JsonWalletStorage(directory.resolve("data"))
                        .load(users.get(1).getId())
                        .orElseThrow();
        Transaction outgoing = sender.getHistory().get(1);
        assertEquals(new BigDecimal("80.00"), sender.getBalance());
        assertEquals(2, sender.getHistory().size());
        assertEquals(outgoing.getTransferId(), recipient.getHistory().get(0).getTransferId());
        assertTrue(first.contains("Перевод: " + outgoing.getTransferId().orElseThrow()));
    }

    @Test
    void cancellingImportOrReachingEndOfInputKeepsCurrentWallet() {
        Path export = directory.resolve("alice.json");
        runApplication(
                "register\nalice\nstudy-password\nlogin\nalice\nstudy-password\n"
                        + "category add\nincome\nЗарплата\ncategory add\nexpense\nЕда\n"
                        + operation("income add", 1, "100")
                        + "export\n"
                        + export
                        + "\nexit\n");
        String cancelled =
                runApplication(
                        "login\nalice\nstudy-password\n"
                                + operation("expense add", 1, "5")
                                + "import\n"
                                + export
                                + "\nno\nbalance\nexit\n");
        assertTrue(cancelled.contains("Импорт отменён."));
        assertTrue(cancelled.contains("Баланс: 95.00"));

        String ended = runApplication("login\nalice\nstudy-password\nimport\n" + export + "\n");
        assertFalse(ended.contains("Кошелёк заменён"));
        assertTrue(
                runApplication("login\nalice\nstudy-password\nbalance\nexit\n")
                        .contains("Баланс: 95.00"));
    }

    @Test
    void newCommandsRequireLoginBeforeAskingForFileOrRecipient() {
        String output = runApplication("export\nimport\ntransfer\nhelp\nexit\n");
        assertEquals(3, output.split("Сначала войдите в аккаунт\\.", -1).length - 1);
        assertFalse(output.contains("Путь нового JSON-файла экспорта:"));
        assertFalse(output.contains("Логин получателя:"));
        assertTrue(output.contains("export — сохранить сводный отчёт"));
        assertTrue(output.contains("import — проверить и заменить кошелёк"));
        assertTrue(output.contains("transfer — перевести деньги"));
    }

    private String operation(String command, int categoryNumber, String amount) {
        return command + "\n" + categoryNumber + "\n" + amount + "\n\n";
    }

    private String runApplication(String commands) {
        Path data = directory.resolve("data");
        UserRepository users = new PersistentUserRepository(new JsonUserStorage(data));
        WalletRepository wallets = new PersistentWalletRepository(new JsonWalletStorage(data));
        AuthenticationService authentication =
                new AuthenticationService(users, new PasswordHasher());
        Clock clock = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
        ReportService reports = new ReportService(authentication, wallets);
        AlertService alerts = new AlertService(authentication, reports);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (Scanner scanner = new Scanner(commands);
                PrintStream output = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            new ConsoleApplication(
                            scanner,
                            output,
                            new SessionService(authentication, wallets),
                            new CategoryService(authentication, wallets),
                            new FinanceService(authentication, wallets, clock),
                            new BudgetService(authentication, wallets),
                            reports,
                            alerts,
                            new TransferService(authentication, users, wallets, clock),
                            new DataExchangeService(
                                    authentication, wallets, new JsonFinancialDataStorage(data)))
                    .run();
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
