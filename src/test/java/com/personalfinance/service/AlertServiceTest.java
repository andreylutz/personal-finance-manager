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
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AlertServiceTest {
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
    private final BudgetService budgetService =
            new BudgetService(authenticationService, walletRepository);
    private final ReportService reportService =
            new ReportService(authenticationService, walletRepository);
    private final AlertService service = new AlertService(authenticationService, reportService);

    @Test
    void rejectsCheckWithoutAuthentication() {
        assertThrows(IllegalStateException.class, () -> service.checkAlerts());
    }

    @Test
    void rejectsCheckAfterLogout() {
        registerAndLogin("student");
        authenticationService.logout();

        assertThrows(IllegalStateException.class, () -> service.checkAlerts());
    }

    @Test
    void doesNotWarnAboutEmptyWalletOrUnusedZeroBudget() {
        registerAndLogin("student");
        assertTrue(service.checkAlerts().isEmpty());
        Category category = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        budgetService.setBudget(category.getId(), BigDecimal.ZERO);

        assertTrue(service.checkAlerts().isEmpty());
    }

    @ParameterizedTest
    @CsvSource(
            value = {
                "0, null", "79.99, null", "80, BUDGET_THRESHOLD_REACHED",
                "99.99, BUDGET_THRESHOLD_REACHED", "100, BUDGET_THRESHOLD_REACHED",
                        "100.01, BUDGET_EXCEEDED"
            },
            nullValues = "null")
    void evaluatesBudgetBoundariesWithoutRounding(String spent, AlertType expected) {
        Category category = createFundedExpenseCategory("student");
        budgetService.setBudget(category.getId(), new BigDecimal("100"));
        if (new BigDecimal(spent).compareTo(BigDecimal.ZERO) > 0) {
            financeService.addExpense(category.getId(), new BigDecimal(spent), "");
        }

        List<FinancialAlert> alerts = service.checkAlerts();

        if (expected == null) {
            assertTrue(alerts.isEmpty());
        } else {
            assertTypes(alerts, expected);
            assertEquals(category.getId(), alerts.get(0).getCategory().orElseThrow().getId());
        }
    }

    @Test
    void anyPositiveExpenseExceedsZeroBudgetWithoutThresholdWarning() {
        Category category = createFundedExpenseCategory("student");
        budgetService.setBudget(category.getId(), BigDecimal.ZERO);
        financeService.addExpense(category.getId(), new BigDecimal("0.01"), "");

        assertTypes(service.checkAlerts(), AlertType.BUDGET_EXCEEDED);
    }

    @Test
    void comparesFractionalThresholdWithoutRoundingItToCents() {
        Category category = createFundedExpenseCategory("student");
        budgetService.setBudget(category.getId(), new BigDecimal("0.03"));
        financeService.addExpense(category.getId(), new BigDecimal("0.02"), "");
        assertTrue(service.checkAlerts().isEmpty());

        financeService.addExpense(category.getId(), new BigDecimal("0.01"), "");

        assertTypes(service.checkAlerts(), AlertType.BUDGET_THRESHOLD_REACHED);
    }

    @Test
    void doesNotWarnForCategoryWithoutBudget() {
        Category category = createFundedExpenseCategory("student");
        financeService.addExpense(category.getId(), new BigDecimal("80"), "");

        assertTrue(service.checkAlerts().isEmpty());
    }

    @Test
    void suppressesRepeatedWarningsButEmitsNewSeverity() {
        Category category = createFundedExpenseCategory("student");
        budgetService.setBudget(category.getId(), new BigDecimal("100"));
        financeService.addExpense(category.getId(), new BigDecimal("80"), "");
        assertTypes(service.checkAlerts(), AlertType.BUDGET_THRESHOLD_REACHED);
        assertTrue(service.checkAlerts().isEmpty());
        financeService.addExpense(category.getId(), new BigDecimal("10"), "");
        assertTrue(service.checkAlerts().isEmpty());
        financeService.addExpense(category.getId(), new BigDecimal("10"), "");
        assertTrue(service.checkAlerts().isEmpty());

        financeService.addExpense(category.getId(), new BigDecimal("0.01"), "");

        assertTypes(service.checkAlerts(), AlertType.BUDGET_EXCEEDED);
        financeService.addExpense(category.getId(), new BigDecimal("1"), "");
        assertTrue(service.checkAlerts().isEmpty());
    }

    @Test
    void warnsAgainAfterBudgetConditionClearsAndReturns() {
        Category category = createFundedExpenseCategory("student");
        budgetService.setBudget(category.getId(), new BigDecimal("100"));
        financeService.addExpense(category.getId(), new BigDecimal("90"), "");
        assertTypes(service.checkAlerts(), AlertType.BUDGET_THRESHOLD_REACHED);
        budgetService.setBudget(category.getId(), new BigDecimal("200"));
        assertTrue(service.checkAlerts().isEmpty());

        budgetService.setBudget(category.getId(), new BigDecimal("100"));

        assertTypes(service.checkAlerts(), AlertType.BUDGET_THRESHOLD_REACHED);
        assertTrue(service.checkAlerts().isEmpty());
    }

    @Test
    void renameDoesNotRepeatWarningAndNewEpisodeUsesCurrentName() {
        Category category = createFundedExpenseCategory("student");
        budgetService.setBudget(category.getId(), new BigDecimal("100"));
        financeService.addExpense(category.getId(), new BigDecimal("80"), "");
        assertTypes(service.checkAlerts(), AlertType.BUDGET_THRESHOLD_REACHED);

        categoryService.renameCategory(category.getId(), "Продукты");

        assertTrue(service.checkAlerts().isEmpty());
        budgetService.setBudget(category.getId(), new BigDecimal("200"));
        assertTrue(service.checkAlerts().isEmpty());
        budgetService.setBudget(category.getId(), new BigDecimal("100"));
        List<FinancialAlert> alerts = service.checkAlerts();
        assertTypes(alerts, AlertType.BUDGET_THRESHOLD_REACHED);
        assertEquals(category.getId(), alerts.get(0).getCategory().orElseThrow().getId());
        assertEquals("Продукты", alerts.get(0).getCategory().orElseThrow().getName());
    }

    @Test
    void warnsAboutExpensesExceedingIncomeOnceUntilRecovery() {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addIncome(salary.getId(), new BigDecimal("100"), "");
        financeService.addExpense(food.getId(), new BigDecimal("100.01"), "");
        List<FinancialAlert> first = service.checkAlerts();
        assertTypes(first, AlertType.EXPENSES_EXCEED_INCOME);
        assertTrue(first.get(0).getCategory().isEmpty());
        financeService.addExpense(food.getId(), new BigDecimal("5"), "");
        assertTrue(service.checkAlerts().isEmpty());
        financeService.addIncome(salary.getId(), new BigDecimal("6"), "");
        assertTrue(service.checkAlerts().isEmpty());

        financeService.addExpense(food.getId(), new BigDecimal("1"), "");

        assertTypes(service.checkAlerts(), AlertType.EXPENSES_EXCEED_INCOME);
    }

    @Test
    void warnsAboutZeroBalanceOncePerOccurrenceWithExistingTransactions() {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addIncome(salary.getId(), new BigDecimal("100"), "");
        financeService.addExpense(food.getId(), new BigDecimal("100"), "");
        List<FinancialAlert> first = service.checkAlerts();
        assertTypes(first, AlertType.ZERO_BALANCE);
        assertTrue(first.get(0).getCategory().isEmpty());
        assertTrue(service.checkAlerts().isEmpty());
        financeService.addIncome(salary.getId(), new BigDecimal("1"), "");
        assertTrue(service.checkAlerts().isEmpty());

        financeService.addExpense(food.getId(), new BigDecimal("1"), "");

        assertTypes(service.checkAlerts(), AlertType.ZERO_BALANCE);
    }

    @Test
    void canWarnAboutBudgetAndWalletInSameCheck() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        budgetService.setBudget(food.getId(), BigDecimal.ZERO);
        financeService.addExpense(food.getId(), new BigDecimal("1"), "");

        assertTypes(
                service.checkAlerts(), AlertType.BUDGET_EXCEEDED, AlertType.EXPENSES_EXCEED_INCOME);
    }

    @Test
    void distinguishesBudgetWarningsForDifferentCategories() {
        Category food = createFundedExpenseCategory("student");
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        budgetService.setBudget(food.getId(), new BigDecimal("100"));
        budgetService.setBudget(taxi.getId(), new BigDecimal("100"));
        financeService.addExpense(food.getId(), new BigDecimal("80"), "");
        financeService.addExpense(taxi.getId(), new BigDecimal("120"), "");

        List<FinancialAlert> alerts = service.checkAlerts();

        assertTypes(alerts, AlertType.BUDGET_THRESHOLD_REACHED, AlertType.BUDGET_EXCEEDED);
        assertEquals(food.getId(), alerts.get(0).getCategory().orElseThrow().getId());
        assertEquals(taxi.getId(), alerts.get(1).getCategory().orElseThrow().getId());
    }

    @Test
    void returnedAlertsAreUnmodifiableAndChecksDoNotChangeWallet() {
        Category food = createFundedExpenseCategory("student");
        budgetService.setBudget(food.getId(), new BigDecimal("100"));
        financeService.addExpense(food.getId(), new BigDecimal("80"), "");
        User user = authenticationService.getCurrentUser().orElseThrow();
        Wallet wallet = walletRepository.getOrCreate(user.getId());
        List<Transaction> history = wallet.getHistory();
        Optional<Budget> budget = wallet.getBudget(food.getId());

        List<FinancialAlert> alerts = service.checkAlerts();

        assertThrows(UnsupportedOperationException.class, () -> alerts.clear());
        assertTrue(service.checkAlerts().isEmpty());
        assertEquals(history, wallet.getHistory());
        assertEquals(budget, wallet.getBudget(food.getId()));
        assertEquals(0, new BigDecimal("920.00").compareTo(wallet.getBalance()));
    }

    @Test
    void keepsWarningStateIndependentForEachUserAndAcrossLogin() {
        Category aliceFood = createFundedExpenseCategory("alice");
        budgetService.setBudget(aliceFood.getId(), new BigDecimal("100"));
        financeService.addExpense(aliceFood.getId(), new BigDecimal("80"), "");
        assertTypes(service.checkAlerts(), AlertType.BUDGET_THRESHOLD_REACHED);
        authenticationService.logout();
        Category bobFood = createFundedExpenseCategory("bob");
        budgetService.setBudget(bobFood.getId(), new BigDecimal("100"));
        financeService.addExpense(bobFood.getId(), new BigDecimal("80"), "");
        assertTypes(service.checkAlerts(), AlertType.BUDGET_THRESHOLD_REACHED);
        authenticationService.logout();

        authenticationService.login("alice", "study-password".toCharArray());

        assertTrue(service.checkAlerts().isEmpty());
        budgetService.setBudget(aliceFood.getId(), new BigDecimal("50"));
        assertTypes(service.checkAlerts(), AlertType.BUDGET_EXCEEDED);
        authenticationService.logout();
        authenticationService.login("bob", "study-password".toCharArray());
        assertTrue(service.checkAlerts().isEmpty());
    }

    private Category createFundedExpenseCategory(String login) {
        registerAndLogin(login);
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        financeService.addIncome(salary.getId(), new BigDecimal("1000"), "");
        return categoryService.createCategory("Еда", CategoryType.EXPENSE);
    }

    private void registerAndLogin(String login) {
        authenticationService.register(login, "study-password".toCharArray());
        authenticationService.login(login, "study-password".toCharArray());
    }

    private void assertTypes(List<FinancialAlert> alerts, AlertType... expected) {
        assertEquals(expected.length, alerts.size());
        for (int index = 0; index < expected.length; index++) {
            assertEquals(expected[index], alerts.get(index).getType());
        }
    }
}
