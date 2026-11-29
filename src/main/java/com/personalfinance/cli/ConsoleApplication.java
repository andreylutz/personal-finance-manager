package com.personalfinance.cli;

import com.personalfinance.domain.model.Budget;
import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.Transaction;
import com.personalfinance.domain.model.TransactionType;
import com.personalfinance.domain.model.User;
import com.personalfinance.infrastructure.persistence.PersistenceException;
import com.personalfinance.service.AlertService;
import com.personalfinance.service.BudgetService;
import com.personalfinance.service.CategoryReport;
import com.personalfinance.service.CategoryService;
import com.personalfinance.service.DataExchangeService;
import com.personalfinance.service.FinanceService;
import com.personalfinance.service.FinancialReport;
import com.personalfinance.service.ReportService;
import com.personalfinance.service.SessionService;
import com.personalfinance.service.TransferService;
import com.personalfinance.util.MoneyUtils;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Scanner;
import java.util.Set;
import java.util.UUID;

public class ConsoleApplication {
    private static final DateTimeFormatter HISTORY_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.uuuu HH:mm:ss");

    private final ConsoleInput input;
    private final PrintStream output;
    private final SessionService sessionService;
    private final CategoryService categoryService;
    private final FinanceService financeService;
    private final BudgetService budgetService;
    private final ReportService reportService;
    private final AlertPrinter alerts;
    private final DataCommands dataCommands;

    public ConsoleApplication(
            Scanner scanner,
            PrintStream output,
            SessionService sessionService,
            CategoryService categoryService,
            FinanceService financeService,
            BudgetService budgetService,
            ReportService reportService,
            AlertService alertService,
            TransferService transferService,
            DataExchangeService dataExchangeService) {
        this.input = new ConsoleInput(scanner, output);
        this.output = output;
        this.sessionService = sessionService;
        this.categoryService = categoryService;
        this.financeService = financeService;
        this.budgetService = budgetService;
        this.reportService = reportService;
        this.alerts = new AlertPrinter(alertService, output);
        this.dataCommands =
                new DataCommands(
                        input,
                        output,
                        sessionService,
                        transferService,
                        dataExchangeService,
                        alerts);
    }

    public void run() {
        output.println("Personal Finance Manager");
        output.println("Введите help для списка команд.");

        try {
            runCommandLoop();
        } finally {
            if (sessionService.getCurrentUser().isPresent()) {
                sessionService.logout();
            }
        }
    }

    private void runCommandLoop() {
        while (true) {
            String input = readLine("> ");
            if (input == null) {
                return;
            }

            String command = input.trim();
            try {
                switch (command) {
                    case "help" -> showHelp();
                    case "register", "login" -> {
                        if (!handleAuthentication(command)) {
                            return;
                        }
                    }
                    case "category add", "category list", "category rename" -> {
                        if (!handleCategories(command)) {
                            return;
                        }
                    }
                    case "income add", "expense add" -> {
                        if (!addFinancialOperation(command)) {
                            return;
                        }
                    }
                    case "history" -> showHistory();
                    case "balance" ->
                            output.println(
                                    "Баланс: " + MoneyUtils.format(financeService.getBalance()));
                    case "budget set" -> {
                        if (!setBudget()) {
                            return;
                        }
                    }
                    case "budget list" -> showBudgets();
                    case "report" -> showReport(false);
                    case "report categories" -> showReport(true);
                    case "report filter" -> {
                        if (!showFilteredReport()) {
                            return;
                        }
                    }
                    case "export", "import", "transfer" -> {
                        if (!dataCommands.execute(command)) {
                            return;
                        }
                    }
                    case "logout" -> {
                        sessionService.logout();
                        output.println("Вы вышли из аккаунта.");
                    }
                    case "exit" -> {
                        if (sessionService.getCurrentUser().isPresent()) {
                            sessionService.logout();
                        }
                        output.println("До свидания!");
                        return;
                    }
                    default ->
                            output.println("Неизвестная команда. Введите help для списка команд.");
                }
            } catch (PersistenceException exception) {
                output.println("Ошибка хранения: " + exception.getMessage());
                if (sessionService.getCurrentUser().isPresent()
                        && (command.equals("logout") || command.equals("exit"))) {
                    output.println(
                            "Сессия остаётся открытой. Исправьте причину ошибки и повторите logout или exit.");
                }
            } catch (IllegalArgumentException | IllegalStateException exception) {
                output.println("Ошибка: " + exception.getMessage());
            }
        }
    }

    /** Возвращает false при завершении ввода, чтобы остановить цикл команд. */
    private boolean handleAuthentication(String command) {
        if (sessionService.getCurrentUser().isPresent()) {
            output.println("Вы уже вошли в аккаунт. Для смены пользователя выполните logout.");
            return true;
        }

        String login = readLine("Логин: ");
        if (login == null) {
            return false;
        }
        String passwordInput = readLine("Пароль: ");
        if (passwordInput == null) {
            return false;
        }

        char[] password = passwordInput.toCharArray();
        try {
            if (command.equals("register")) {
                User user = sessionService.register(login, password);
                output.println(
                        "Пользователь "
                                + user.getLogin()
                                + " зарегистрирован. Войдите командой login.");
            } else {
                User user = sessionService.login(login, password);
                output.println("Вход выполнен: " + user.getLogin() + ".");
                showNewAlerts();
            }
            return true;
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private boolean handleCategories(String command) {
        // Получение категорий проверяет сессию до запроса данных команды.
        List<Category> categories = categoryService.getCategories();
        return switch (command) {
            case "category add" -> addCategory();
            case "category list" -> {
                showCategories(categories);
                yield true;
            }
            case "category rename" -> renameCategory(categories);
            default -> throw new IllegalArgumentException("Неизвестная команда категорий.");
        };
    }

    private boolean addCategory() {
        String typeInput = readLine("Тип категории (income — доход, expense — расход): ");
        if (typeInput == null) {
            return false;
        }
        CategoryType type = parseCategoryType(typeInput);

        String name = readLine("Название категории: ");
        if (name == null) {
            return false;
        }

        Category category = categoryService.createCategory(name, type);
        output.println("Категория создана: " + formatCategory(category) + ".");
        return true;
    }

    private boolean renameCategory(List<Category> categories) {
        showCategories(categories);
        if (categories.isEmpty()) {
            return true;
        }

        String numberInput = readLine("Номер категории: ");
        if (numberInput == null) {
            return false;
        }
        Category selectedCategory = selectCategory(categories, numberInput);

        String newName = readLine("Новое название: ");
        if (newName == null) {
            return false;
        }

        Category renamedCategory =
                categoryService.renameCategory(selectedCategory.getId(), newName);
        output.println("Категория переименована: " + formatCategory(renamedCategory) + ".");
        return true;
    }

    private void showCategories(List<Category> categories) {
        if (categories.isEmpty()) {
            output.println("Категории пока не созданы.");
            return;
        }

        output.println("Категории:");
        for (int index = 0; index < categories.size(); index++) {
            output.println((index + 1) + ". " + formatCategory(categories.get(index)));
        }
    }

    private Category selectCategory(List<Category> categories, String input) {
        String errorMessage = "Введите номер категории от 1 до " + categories.size() + ".";
        int number;
        try {
            number = Integer.parseInt(input.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(errorMessage, exception);
        }
        if (number < 1 || number > categories.size()) {
            throw new IllegalArgumentException(errorMessage);
        }
        return categories.get(number - 1);
    }

    private boolean addFinancialOperation(String command) {
        TransactionType type =
                command.equals("income add") ? TransactionType.INCOME : TransactionType.EXPENSE;
        List<Category> categories = getCategoriesForType(type.getCategoryType());
        if (categories.isEmpty()) {
            String group = type == TransactionType.INCOME ? "доходов" : "расходов";
            output.println("Категории " + group + " пока не созданы. Используйте category add.");
            return true;
        }
        showCategories(categories);

        String numberInput = readLine("Номер категории: ");
        if (numberInput == null) {
            return false;
        }
        Category category = selectCategory(categories, numberInput);
        String amountInput = readLine("Сумма: ");
        if (amountInput == null) {
            return false;
        }
        BigDecimal amount = MoneyUtils.parsePositive(amountInput);
        String description = readLine("Описание (можно оставить пустым): ");
        if (description == null) {
            return false;
        }

        Transaction transaction =
                type == TransactionType.INCOME
                        ? financeService.addIncome(category.getId(), amount, description)
                        : financeService.addExpense(category.getId(), amount, description);
        output.println(
                formatCategoryType(type.getCategoryType())
                        + " добавлен: "
                        + MoneyUtils.format(transaction.getAmount())
                        + " — "
                        + category.getName()
                        + ".");
        showNewAlerts();
        return true;
    }

    private List<Category> getCategoriesForType(CategoryType type) {
        List<Category> result = new ArrayList<>();
        for (Category category : categoryService.getCategories()) {
            if (category.getType() == type) {
                result.add(category);
            }
        }
        return result;
    }

    private boolean setBudget() {
        List<Category> categories = getCategoriesForType(CategoryType.EXPENSE);
        if (categories.isEmpty()) {
            output.println("Категории расходов пока не созданы. Используйте category add.");
            return true;
        }
        showCategories(categories);

        String numberInput = readLine("Номер категории: ");
        if (numberInput == null) {
            return false;
        }
        Category category = selectCategory(categories, numberInput);
        String limitInput = readLine("Лимит бюджета (0 допускается): ");
        if (limitInput == null) {
            return false;
        }

        BigDecimal limit = MoneyUtils.parseNonNegative(limitInput);
        Budget budget = budgetService.setBudget(category.getId(), limit);
        output.println(
                "Бюджет установлен: "
                        + category.getName()
                        + " — "
                        + MoneyUtils.format(budget.getLimit())
                        + ".");
        showNewAlerts();
        return true;
    }

    private void showNewAlerts() {
        alerts.show();
    }

    private void showBudgets() {
        List<Category> categories = getCategoriesForType(CategoryType.EXPENSE);
        boolean hasBudgets = false;
        for (Category category : categories) {
            Optional<Budget> budget = budgetService.getBudget(category.getId());
            if (budget.isEmpty()) {
                continue;
            }
            if (!hasBudgets) {
                output.println("Бюджеты категорий:");
                hasBudgets = true;
            }
            BigDecimal spent = budgetService.getSpentAmount(category.getId()).orElseThrow();
            BigDecimal remaining = budgetService.getRemainingBudget(category.getId()).orElseThrow();
            output.println(
                    category.getName()
                            + " | Лимит: "
                            + MoneyUtils.format(budget.get().getLimit())
                            + " | Потрачено: "
                            + MoneyUtils.format(spent)
                            + " | Остаток: "
                            + MoneyUtils.format(remaining));
        }
        if (!hasBudgets) {
            output.println("Бюджеты пока не установлены. Используйте budget set.");
        }
    }

    private void showReport(boolean includeCategories) {
        FinancialReport report = reportService.generateReport();
        showReportTotals(report, false);
        if (includeCategories) {
            showCategoryReports(report);
        }
    }

    private boolean showFilteredReport() {
        List<Category> categories = categoryService.getCategories();
        if (categories.isEmpty()) {
            output.println("Категории пока не созданы. Используйте category add.");
            return true;
        }
        showCategories(categories);
        String categoryInput = readLine("Номера категорий через запятую (Enter — все): ");
        if (categoryInput == null) {
            return false;
        }
        Set<UUID> categoryIds = parseCategoryIds(categories, categoryInput);
        String startInput = readLine("Дата начала (ГГГГ-ММ-ДД, Enter — без ограничения): ");
        if (startInput == null) {
            return false;
        }
        LocalDate startDate = parseOptionalDate(startInput);
        String endInput = readLine("Дата окончания (ГГГГ-ММ-ДД, Enter — без ограничения): ");
        if (endInput == null) {
            return false;
        }
        LocalDate endDate = parseOptionalDate(endInput);
        FinancialReport report = reportService.generateReport(categoryIds, startDate, endDate);
        output.println(
                "Период: "
                        + (startDate == null ? "без ограничения" : startDate)
                        + " — "
                        + (endDate == null ? "без ограничения" : endDate));
        output.println("Итоги относятся к выбранным категориям и датам.");
        output.println("Бюджеты рассчитаны по всей истории кошелька.");
        showReportTotals(report, true);
        showCategoryReports(report);
        return true;
    }

    private Set<UUID> parseCategoryIds(List<Category> categories, String input) {
        Set<UUID> categoryIds = new LinkedHashSet<>();
        if (!input.isBlank()) {
            for (String number : input.split(",", -1)) {
                categoryIds.add(selectCategory(categories, number).getId());
            }
        }
        return categoryIds;
    }

    private LocalDate parseOptionalDate(String input) {
        if (input.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(input.strip());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(
                    "Введите дату в формате ГГГГ-ММ-ДД, например 2026-11-29.", exception);
        }
    }

    private void showReportTotals(FinancialReport report, boolean filtered) {
        output.println(filtered ? "Отчёт по выборке:" : "Финансовый отчёт:");
        output.println(
                (filtered ? "Доходы выборки: " : "Общие доходы: ")
                        + MoneyUtils.format(report.getTotalIncome()));
        output.println(
                (filtered ? "Расходы выборки: " : "Общие расходы: ")
                        + MoneyUtils.format(report.getTotalExpenses()));
        output.println(
                (filtered ? "Баланс выборки: " : "Баланс: ")
                        + MoneyUtils.format(report.getBalance()));
        if (!report.hasTransactions()) {
            output.println("Операций по условиям отчёта нет.");
        }
    }

    private void showCategoryReports(FinancialReport report) {
        showCategoryReports("Доходы по категориям:", report.getIncomeByCategory());
        showCategoryReports("Расходы по категориям:", report.getExpensesByCategory());
    }

    private void showCategoryReports(String title, List<CategoryReport> categories) {
        output.println(title);
        if (categories.isEmpty()) {
            output.println("Категории пока не созданы.");
            return;
        }
        for (CategoryReport categoryReport : categories) {
            Category category = categoryReport.getCategory();
            String line =
                    category.getName()
                            + " | "
                            + formatCategoryType(category.getType())
                            + ": "
                            + MoneyUtils.format(categoryReport.getTotalAmount());
            if (category.getType() == CategoryType.EXPENSE) {
                if (categoryReport.getBudgetLimit().isPresent()) {
                    line +=
                            " | Лимит: "
                                    + MoneyUtils.format(
                                            categoryReport.getBudgetLimit().orElseThrow())
                                    + " | Остаток: "
                                    + MoneyUtils.format(
                                            categoryReport.getRemainingBudget().orElseThrow());
                } else {
                    line += " | Бюджет: не установлен";
                }
            }
            output.println(line);
        }
    }

    private void showHistory() {
        List<Transaction> history = financeService.getHistory();
        if (history.isEmpty()) {
            output.println("Операций пока нет.");
            return;
        }
        Map<UUID, String> categoryNames = new HashMap<>();
        for (Category category : categoryService.getCategories()) {
            categoryNames.put(category.getId(), category.getName());
        }

        output.println("История операций:");
        for (int index = 0; index < history.size(); index++) {
            Transaction transaction = history.get(index);
            String categoryName =
                    categoryNames.getOrDefault(transaction.getCategoryId(), "Категория не найдена");
            String line =
                    (index + 1)
                            + ". "
                            + transaction.getOccurredAt().format(HISTORY_DATE_FORMAT)
                            + " | "
                            + formatCategoryType(transaction.getType().getCategoryType())
                            + " | "
                            + MoneyUtils.format(transaction.getAmount())
                            + " | "
                            + categoryName;
            if (!transaction.getDescription().isEmpty()) {
                line += " | " + transaction.getDescription();
            }
            if (transaction.getTransferId().isPresent()) {
                line += " | Перевод: " + transaction.getTransferId().orElseThrow();
            }
            output.println(line);
        }
    }

    private CategoryType parseCategoryType(String input) {
        return switch (input.trim().toLowerCase(Locale.ROOT)) {
            case "income" -> CategoryType.INCOME;
            case "expense" -> CategoryType.EXPENSE;
            default ->
                    throw new IllegalArgumentException(
                            "Тип категории должен быть income или expense.");
        };
    }

    private String formatCategory(Category category) {
        return formatCategoryType(category.getType()) + " — " + category.getName();
    }

    private String formatCategoryType(CategoryType type) {
        return switch (type) {
            case INCOME -> "Доход";
            case EXPENSE -> "Расход";
        };
    }

    private String readLine(String prompt) {
        return input.readLine(prompt);
    }

    private void showHelp() {
        output.println("Доступные команды:");
        output.println("  help — показать справку");
        output.println("  register — зарегистрировать пользователя");
        output.println("  login — войти в аккаунт");
        output.println("  logout — выйти из аккаунта");
        output.println("  category add — создать категорию");
        output.println("  category list — показать категории");
        output.println("  category rename — переименовать категорию");
        output.println("  income add — добавить доход");
        output.println("  expense add — добавить расход");
        output.println("  history — показать историю операций");
        output.println("  balance — показать баланс");
        output.println("  budget set — установить или изменить бюджет категории расходов");
        output.println("  budget list — показать бюджеты, расходы и остатки");
        output.println("  report — показать общие доходы, расходы и баланс");
        output.println("  report categories — показать отчёт с категориями и бюджетами");
        output.println("  report filter — выбрать категории и период отчёта");
        output.println("  export — сохранить сводный отчёт и финансовые данные в JSON");
        output.println("  import — проверить и заменить кошелёк данными своего экспорта");
        output.println("  transfer — перевести деньги другому пользователю");
        output.println("  exit — завершить приложение");
    }
}
