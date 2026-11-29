package com.personalfinance.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.User;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.infrastructure.memory.InMemoryWalletRepository;
import com.personalfinance.infrastructure.persistence.JsonFinancialDataStorage;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConsoleApplicationTest {
    private final UserRepository repository = new InMemoryUserRepository();
    private final PasswordHasher passwordHasher = new PasswordHasher();
    private final AuthenticationService authenticationService =
            new AuthenticationService(repository, passwordHasher);
    private final WalletRepository walletRepository = new InMemoryWalletRepository();
    private final CategoryService categoryService =
            new CategoryService(authenticationService, walletRepository);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
    private final FinanceService financeService =
            new FinanceService(authenticationService, walletRepository, clock);
    private final BudgetService budgetService =
            new BudgetService(authenticationService, walletRepository);
    private final ReportService reportService =
            new ReportService(authenticationService, walletRepository);
    private final AlertService alertService =
            new AlertService(authenticationService, reportService);
    private final SessionService sessionService =
            new SessionService(authenticationService, walletRepository);

    @Test
    void showsAvailableCommandsForHelp() {
        String output = runApplication("help\nexit\n");

        assertTrue(output.contains("help — показать справку"));
        assertTrue(output.contains("register — зарегистрировать пользователя"));
        assertTrue(output.contains("login — войти в аккаунт"));
        assertTrue(output.contains("logout — выйти из аккаунта"));
        assertTrue(output.contains("category add — создать категорию"));
        assertTrue(output.contains("category list — показать категории"));
        assertTrue(output.contains("category rename — переименовать категорию"));
        assertTrue(output.contains("income add — добавить доход"));
        assertTrue(output.contains("expense add — добавить расход"));
        assertTrue(output.contains("history — показать историю операций"));
        assertTrue(output.contains("balance — показать баланс"));
        assertTrue(
                output.contains("budget set — установить или изменить бюджет категории расходов"));
        assertTrue(output.contains("budget list — показать бюджеты, расходы и остатки"));
        assertTrue(output.contains("report — показать общие доходы, расходы и баланс"));
        assertTrue(output.contains("report categories — показать отчёт с категориями и бюджетами"));
        assertTrue(output.contains("report filter — выбрать категории и период отчёта"));
        assertTrue(output.contains("exit — завершить приложение"));
        assertFalse(output.contains("Неизвестная команда"));
    }

    @Test
    void continuesAfterUnknownCommand() {
        String output = runApplication("unknown\nhelp\nexit\n");

        assertTrue(output.contains("Неизвестная команда. Введите help для списка команд."));
        assertTrue(output.contains("Доступные команды:"));
        assertTrue(output.contains("До свидания!"));
    }

    @Test
    void registersLogsInAndLogsOutWithoutPrintingPassword() {
        String commands =
                "register\n  STUDENT  \n  УчебныйПароль  \n"
                        + "login\nstudent\n  УчебныйПароль  \nlogout\nexit\n";

        String output = runApplication(commands);

        assertTrue(
                output.contains("Пользователь student зарегистрирован. Войдите командой login."));
        assertTrue(output.contains("Вход выполнен: student."));
        assertTrue(output.contains("Вы вышли из аккаунта."));
        assertFalse(output.contains("Ошибка:"));
        assertFalse(output.contains("УчебныйПароль"));
        assertTrue(
                passwordHasher.verify(
                        "  УчебныйПароль  ".toCharArray(),
                        repository.findByLogin("student").orElseThrow().getPasswordHash()));
        assertTrue(authenticationService.getCurrentUser().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"register\nstudent\n", "login\nstudent\n"})
    void stopsWhenInputEndsDuringCredentialEntry(String commands) {
        String output = runApplication(commands);

        assertTrue(output.contains("Ввод завершён."));
        assertFalse(output.contains("Ошибка:"));
        assertTrue(repository.findByLogin("student").isEmpty());
        assertTrue(authenticationService.getCurrentUser().isEmpty());
    }

    @Test
    void addsListsAndRenamesCategoryWithSpacesInName() {
        User user = loginStudent();

        String output =
                runApplication(
                        "category add\nexpense\nКоммунальные услуги\ncategory list\n"
                                + "category rename\n1\nОплата жилья\ncategory list\nexit\n");

        assertTrue(output.contains("Категория создана: Расход — Коммунальные услуги."));
        assertTrue(output.contains("1. Расход — Коммунальные услуги"));
        assertTrue(output.contains("Категория переименована: Расход — Оплата жилья."));
        assertTrue(output.contains("1. Расход — Оплата жилья"));
        assertFalse(output.contains("Ошибка:"));
        assertEquals(
                "Оплата жилья",
                walletRepository.getOrCreate(user.getId()).getCategories().get(0).getName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"category add"})
    void rejectsCategoryCommandsWithoutLoginBeforeRequestingData(String command) {
        String output = runApplication(command + "\nhelp\nexit\n");

        assertTrue(output.contains("Ошибка: Сначала войдите в аккаунт."));
        assertTrue(output.contains("Доступные команды:"));
        assertFalse(output.contains("Тип категории ("));
        assertFalse(output.contains("Название категории:"));
        assertFalse(output.contains("Номер категории:"));
    }

    @Test
    void reportsDuplicateCategoryAndKeepsExistingCategory() {
        User user = loginStudent();
        Category original = categoryService.createCategory("Еда", CategoryType.EXPENSE);

        String output = runApplication("category add\nexpense\n  еДа  \ncategory list\nexit\n");

        assertTrue(
                output.contains(
                        "Ошибка: Категория с таким названием уже существует для выбранного типа."));
        assertTrue(output.contains("1. Расход — Еда"));
        assertEquals(List.of(original), walletRepository.getOrCreate(user.getId()).getCategories());
    }

    @Test
    void addsIncomeAndExpenseAndDisplaysHistoryAndBalance() {
        User user = loginStudent();
        Category expense = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Category income = categoryService.createCategory("Зарплата", CategoryType.INCOME);

        String output =
                runApplication(
                        "income add\n1\n100.5\nОплата труда\n"
                                + "expense add\n1\n30.25\n\nhistory\nbalance\nexit\n");

        assertTrue(output.contains("Доход добавлен: 100.50 — Зарплата."));
        assertTrue(output.contains("Расход добавлен: 30.25 — Еда."));
        assertTrue(
                output.contains(
                        "1. 29.11.2026 12:00:00 | Доход | 100.50 | Зарплата | Оплата труда"));
        assertTrue(output.contains("2. 29.11.2026 12:00:00 | Расход | 30.25 | Еда"));
        assertTrue(output.contains("Баланс: 70.25"));
        assertFalse(output.contains("Ошибка:"));
        List<Transaction> history = walletRepository.getOrCreate(user.getId()).getHistory();
        assertEquals(2, history.size());
        assertEquals(income.getId(), history.get(0).getCategoryId());
        assertEquals(expense.getId(), history.get(1).getCategoryId());
        assertEquals("", history.get(1).getDescription());
    }

    @ParameterizedTest
    @ValueSource(strings = {"income add", "balance"})
    void rejectsFinancialCommandsWithoutAuthentication(String command) {
        String output = runApplication(command + "\nhelp\nexit\n");

        assertTrue(output.contains("Ошибка: Сначала войдите в аккаунт."));
        assertTrue(output.contains("Доступные команды:"));
        assertFalse(output.contains("Номер категории:"));
        assertFalse(output.contains("Сумма:"));
        assertFalse(output.contains("История операций:"));
        assertFalse(output.contains("Баланс:"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-1", "12.345"})
    void reportsInvalidAmountWithoutAddingOperation(String amount) {
        User user = loginStudent();
        categoryService.createCategory("Зарплата", CategoryType.INCOME);

        String output = runApplication("income add\n1\n" + amount + "\nhelp\nexit\n");

        assertTrue(output.contains("Ошибка:"));
        assertTrue(output.contains("Доступные команды:"));
        assertFalse(output.contains("Описание ("));
        assertTrue(walletRepository.getOrCreate(user.getId()).getHistory().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"income add\n1\n10\n", "expense add\n1\n10\n"})
    void cancelsIncompleteFinancialOperationWhenInputEnds(String commands) {
        User user = loginStudent();
        categoryService.createCategory("Зарплата", CategoryType.INCOME);
        categoryService.createCategory("Еда", CategoryType.EXPENSE);

        String output = runApplication(commands);

        assertTrue(output.contains("Ввод завершён."));
        assertFalse(output.contains("Ошибка:"));
        assertTrue(walletRepository.getOrCreate(user.getId()).getHistory().isEmpty());
        assertTrue(authenticationService.getCurrentUser().isEmpty());
    }

    @Test
    void displaysCurrentCategoryNameInHistoryAfterRename() {
        loginStudent();
        Category category = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addExpense(category.getId(), new BigDecimal("10.00"), "Покупка");
        categoryService.renameCategory(category.getId(), "Продукты");

        String output = runApplication("history\nexit\n");

        assertTrue(output.contains("Расход | 10.00 | Продукты | Покупка"));
        assertFalse(output.contains("Еда"));
    }

    @Test
    void keepsHistoryAndBalancePrivateWhenSwitchingUsers() {
        authenticationService.register("alice", "alice-password".toCharArray());
        authenticationService.register("bob", "bob-password".toCharArray());
        authenticationService.login("alice", "alice-password".toCharArray());
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        financeService.addIncome(salary.getId(), new BigDecimal("10.00"), "Доход Alice");
        authenticationService.logout();
        authenticationService.login("bob", "bob-password".toCharArray());
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        financeService.addExpense(taxi.getId(), new BigDecimal("3.00"), "Расход Bob");
        authenticationService.logout();
        authenticationService.login("alice", "alice-password".toCharArray());

        String output =
                runApplication(
                        "history\nbalance\nlogout\nlogin\nbob\nbob-password\nhistory\nbalance\nexit\n");

        String aliceOutput = output.substring(0, output.lastIndexOf("Вход выполнен: bob."));
        String bobOutput = output.substring(output.lastIndexOf("Вход выполнен: bob."));
        assertTrue(aliceOutput.contains("Доход | 10.00 | Зарплата | Доход Alice"));
        assertTrue(aliceOutput.contains("Баланс: 10.00"));
        assertFalse(aliceOutput.contains("Такси"));
        assertTrue(bobOutput.contains("Расход | 3.00 | Такси | Расход Bob"));
        assertTrue(bobOutput.contains("Баланс: -3.00"));
        assertFalse(bobOutput.contains("Зарплата"));
        assertFalse(output.contains("Ошибка:"));
    }

    @Test
    void addsExpenseWithoutIncomeAndDisplaysNegativeBalance() {
        loginStudent();
        categoryService.createCategory("Еда", CategoryType.EXPENSE);

        String output = runApplication("expense add\n1\n5.5\n\nbalance\nexit\n");

        assertTrue(output.contains("Расход добавлен: 5.50 — Еда."));
        assertTrue(output.contains("Баланс: -5.50"));
        assertFalse(output.contains("Ошибка:"));
    }

    private User loginStudent() {
        authenticationService.register("student", "study-password".toCharArray());
        return authenticationService.login("student", "study-password".toCharArray());
    }

    private String runApplication(String commands) {
        ByteArrayOutputStream outputBuffer = new ByteArrayOutputStream();
        try (Scanner scanner = new Scanner(commands);
                PrintStream output = new PrintStream(outputBuffer, true, StandardCharsets.UTF_8)) {
            ConsoleApplication application =
                    new ConsoleApplication(
                            scanner,
                            output,
                            sessionService,
                            categoryService,
                            financeService,
                            budgetService,
                            reportService,
                            alertService,
                            new TransferService(
                                    authenticationService, repository, walletRepository, clock),
                            new DataExchangeService(
                                    authenticationService,
                                    walletRepository,
                                    new JsonFinancialDataStorage(Path.of("data"))));
            application.run();
        }
        return outputBuffer.toString(StandardCharsets.UTF_8);
    }
}
