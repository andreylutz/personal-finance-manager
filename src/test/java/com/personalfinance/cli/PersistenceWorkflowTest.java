package com.personalfinance.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.User;
import com.personalfinance.domain.model.Wallet;
import com.personalfinance.infrastructure.persistence.JsonFinancialDataStorage;
import com.personalfinance.infrastructure.persistence.JsonUserStorage;
import com.personalfinance.infrastructure.persistence.JsonWalletStorage;
import com.personalfinance.infrastructure.persistence.PersistenceException;
import com.personalfinance.infrastructure.persistence.PersistentUserRepository;
import com.personalfinance.infrastructure.persistence.PersistentWalletRepository;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.repository.WalletStorage;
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
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PersistenceWorkflowTest {
    @TempDir Path directory;

    @Test
    void registrationIsSavedWithoutLoggingIn() throws IOException {
        String first = runApplication("register\nstudent\nstudy-password\nexit\n");

        assertTrue(first.contains("Пользователь student зарегистрирован."));
        List<User> users = new JsonUserStorage(directory).load();
        assertEquals(1, users.size());
        assertFalse(Files.exists(walletPath(users.get(0).getId())));
        assertFalse(
                Files.readString(directory.resolve("users.json"), StandardCharsets.UTF_8)
                        .contains("study-password"));

        String restarted = runApplication("login\nstudent\nstudy-password\nbalance\nexit\n");

        assertTrue(restarted.contains("Вход выполнен: student."));
        assertTrue(restarted.contains("Баланс: 0.00"));
        assertTrue(Files.isRegularFile(walletPath(users.get(0).getId())));
        assertFalse(restarted.contains("Ошибка"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"logout\nexit\n", "exit\n", ""})
    void savesWalletOnLogoutExitOrEndOfInputAndRestoresAfterRestart(String ending) {
        String commands =
                "register\nstudent\nstudy-password\nlogin\nstudent\nstudy-password\n"
                        + "category add\nincome\nЗарплата\ncategory add\nexpense\nЕда\n"
                        + "income add\n1\n100.50\nОплата труда\nexpense add\n1\n30.25\nПокупка продуктов\n"
                        + "category rename\n2\nПродукты\nbudget set\n1\n50\n";

        String first = runApplication(commands + ending);
        String restarted =
                runApplication(
                        "login\nstudent\nstudy-password\nreport categories\nhistory\nexit\n");

        assertFalse(first.contains("Ошибка"));
        assertTrue(restarted.contains("Общие доходы: 100.50"));
        assertTrue(restarted.contains("Общие расходы: 30.25"));
        assertTrue(restarted.contains("Баланс: 70.25"));
        assertTrue(restarted.contains("Продукты | Расход: 30.25 | Лимит: 50.00 | Остаток: 19.75"));
        assertTrue(
                restarted.contains(
                        "29.11.2026 12:00:00 | Расход | 30.25 | Продукты | Покупка продуктов"));
        assertFalse(restarted.contains("Ошибка"));
    }

    @Test
    void savesIndependentWalletsWhenSwitchingUsersAndRestarting() {
        String output =
                runApplication(
                        "register\nalice\nstudy-password\nregister\nbob\nstudy-password\n"
                                + "login\nalice\nstudy-password\ncategory add\nincome\nЗарплата Алисы\nincome add\n1\n100\n\n"
                                + "logout\nlogin\nbob\nstudy-password\ncategory add\nexpense\nТакси Боба\nexpense add\n1\n7\n\n"
                                + "logout\nlogin\nalice\nstudy-password\nreport categories\nexit\n");

        String aliceReport = output.substring(output.lastIndexOf("Финансовый отчёт:"));
        assertTrue(aliceReport.contains("Баланс: 100.00"));
        assertTrue(aliceReport.contains("Зарплата Алисы | Доход: 100.00"));
        assertFalse(aliceReport.contains("Такси Боба"));
        String restarted = runApplication("login\nbob\nstudy-password\nreport categories\nexit\n");
        assertTrue(restarted.contains("Баланс: -7.00"));
        assertTrue(restarted.contains("Такси Боба | Расход: 7.00"));
        assertFalse(restarted.contains("Зарплата Алисы"));
        List<User> users = new JsonUserStorage(directory).load();
        assertEquals(2, users.size());
        for (User user : users) {
            assertTrue(Files.isRegularFile(walletPath(user.getId())));
            assertFalse(
                    Files.exists(directory.resolve("wallets").resolve(user.getLogin() + ".json")));
        }
        assertFalse(output.contains("Ошибка"));
        assertFalse(restarted.contains("Ошибка"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"logout", "exit"})
    void failedSaveKeepsConsoleSessionAndAllowsRetry(String command) {
        TransientWriteFailure storage = new TransientWriteFailure();

        String output =
                runApplication(
                        "register\nstudent\nstudy-password\nlogin\nstudent\nstudy-password\n"
                                + "category add\nincome\nЗарплата\nincome add\n1\n100\n\n"
                                + command
                                + "\nlogin\nbalance\nexit\n",
                        storage);

        assertTrue(output.contains("Ошибка хранения: Тестовая ошибка записи."));
        assertTrue(output.contains("Сессия остаётся открытой."));
        assertTrue(output.contains("Вы уже вошли в аккаунт."));
        assertTrue(output.contains("Баланс: 100.00"));
        assertFalse(output.contains("Вы вышли из аккаунта."));
        assertEquals(output.indexOf("До свидания!"), output.lastIndexOf("До свидания!"));
        assertTrue(output.indexOf("До свидания!") > output.indexOf("Баланс: 100.00"));
        User user = new JsonUserStorage(directory).load().get(0);
        Wallet saved = new JsonWalletStorage(directory).load(user.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("100.00").compareTo(saved.getBalance()));
    }

    @Test
    void corruptedWalletPreventsLoginWithoutBlockingAnotherUserOrOverwritingFile()
            throws IOException {
        runApplication("register\nalice\nstudy-password\nregister\nbob\nstudy-password\nexit\n");
        User alice = new JsonUserStorage(directory).load().get(0);
        Files.createDirectories(walletPath(alice.getId()).getParent());
        Files.writeString(walletPath(alice.getId()), "{", StandardCharsets.UTF_8);

        String output =
                runApplication(
                        "login\nalice\nstudy-password\nbalance\n"
                                + "login\nbob\nstudy-password\ncategory add\nexpense\nТакси Боба\nexpense add\n1\n7\n\nexit\n");

        assertTrue(output.contains("Ошибка хранения:"));
        assertTrue(output.contains("Ошибка: Сначала войдите в аккаунт."));
        assertFalse(output.contains("Вход выполнен: alice."));
        assertTrue(output.contains("Вход выполнен: bob."));
        assertEquals("{", Files.readString(walletPath(alice.getId()), StandardCharsets.UTF_8));
        User bob = new JsonUserStorage(directory).load().get(1);
        assertEquals(
                0,
                new BigDecimal("-7.00")
                        .compareTo(
                                new JsonWalletStorage(directory)
                                        .load(bob.getId())
                                        .orElseThrow()
                                        .getBalance()));
    }

    @Test
    void endOfInputPropagatesSaveFailureInsteadOfReportingSuccessfulExit() {
        TransientWriteFailure storage = new TransientWriteFailure();

        assertThrows(
                PersistenceException.class,
                () ->
                        runApplication(
                                "register\nstudent\nstudy-password\nlogin\nstudent\nstudy-password\n",
                                storage));
    }

    private Path walletPath(UUID userId) {
        return directory.resolve("wallets").resolve(userId + ".json");
    }

    private String runApplication(String commands) {
        return runApplication(commands, new JsonWalletStorage(directory));
    }

    private String runApplication(String commands, WalletStorage storage) {
        UserRepository userRepository =
                new PersistentUserRepository(new JsonUserStorage(directory));
        WalletRepository walletRepository = new PersistentWalletRepository(storage);
        AuthenticationService authenticationService =
                new AuthenticationService(userRepository, new PasswordHasher());
        SessionService sessionService = new SessionService(authenticationService, walletRepository);
        CategoryService categories = new CategoryService(authenticationService, walletRepository);
        FinanceService finances =
                new FinanceService(
                        authenticationService,
                        walletRepository,
                        Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC));
        BudgetService budgets = new BudgetService(authenticationService, walletRepository);
        ReportService reports = new ReportService(authenticationService, walletRepository);
        AlertService alerts = new AlertService(authenticationService, reports);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (Scanner scanner = new Scanner(commands);
                PrintStream output = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            new ConsoleApplication(
                            scanner,
                            output,
                            sessionService,
                            categories,
                            finances,
                            budgets,
                            reports,
                            alerts,
                            new TransferService(
                                    authenticationService,
                                    userRepository,
                                    walletRepository,
                                    Clock.systemUTC()),
                            new DataExchangeService(
                                    authenticationService,
                                    walletRepository,
                                    new JsonFinancialDataStorage(directory)))
                    .run();
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private final class TransientWriteFailure implements WalletStorage {
        private final WalletStorage delegate = new JsonWalletStorage(directory);
        private boolean failNextSave = true;

        @Override
        public Optional<Wallet> load(UUID userId) {
            return delegate.load(userId);
        }

        @Override
        public void save(UUID userId, Wallet wallet) {
            if (failNextSave) {
                failNextSave = false;
                throw new PersistenceException("Тестовая ошибка записи.");
            }
            delegate.save(userId, wallet);
        }

        @Override
        public void saveTransfer(
                UUID senderId, Wallet senderWallet, UUID recipientId, Wallet recipientWallet) {
            delegate.saveTransfer(senderId, senderWallet, recipientId, recipientWallet);
        }
    }
}
