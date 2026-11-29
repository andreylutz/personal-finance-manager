package com.personalfinance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.User;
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

class ReportServiceTest {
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
    private final ReportService service =
            new ReportService(authenticationService, walletRepository);

    @Test
    void returnsZeroTotalsAndEmptyListsForEmptyWallet() {
        registerAndLogin("student");

        FinancialReport report = service.generateReport();

        assertAmount("0.00", report.getTotalIncome());
        assertAmount("0.00", report.getTotalExpenses());
        assertAmount("0.00", report.getBalance());
        assertTrue(report.getIncomeByCategory().isEmpty());
        assertTrue(report.getExpensesByCategory().isEmpty());
        assertFalse(report.hasTransactions());
    }

    @Test
    void calculatesTotalsCategoryAmountsAndBudgetBalances() {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category bonus = categoryService.createCategory("Бонус", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        financeService.addIncome(salary.getId(), new BigDecimal("1000.10"), "");
        financeService.addIncome(salary.getId(), new BigDecimal("200.20"), "");
        financeService.addIncome(bonus.getId(), new BigDecimal("50"), "");
        financeService.addExpense(food.getId(), new BigDecimal("30.10"), "");
        financeService.addExpense(food.getId(), new BigDecimal("10.20"), "");
        financeService.addExpense(taxi.getId(), new BigDecimal("15.50"), "");
        budgetService.setBudget(food.getId(), new BigDecimal("100"));
        budgetService.setBudget(taxi.getId(), new BigDecimal("10"));

        FinancialReport report = service.generateReport();

        assertAmount("1250.30", report.getTotalIncome());
        assertAmount("55.80", report.getTotalExpenses());
        assertAmount("1194.50", report.getBalance());
        assertAmount(
                "1200.30",
                findCategory(report.getIncomeByCategory(), salary.getId()).getTotalAmount());
        assertAmount(
                "50.00",
                findCategory(report.getIncomeByCategory(), bonus.getId()).getTotalAmount());
        CategoryReport foodReport = findCategory(report.getExpensesByCategory(), food.getId());
        assertAmount("40.30", foodReport.getTotalAmount());
        assertAmount("100.00", foodReport.getBudgetLimit().orElseThrow());
        assertAmount("59.70", foodReport.getRemainingBudget().orElseThrow());
        CategoryReport taxiReport = findCategory(report.getExpensesByCategory(), taxi.getId());
        assertAmount("15.50", taxiReport.getTotalAmount());
        assertAmount("10.00", taxiReport.getBudgetLimit().orElseThrow());
        assertAmount("-5.50", taxiReport.getRemainingBudget().orElseThrow());
    }

    @Test
    void keepsSameNamedIncomeAndExpenseCategoriesSeparateByIdentifier() {
        registerAndLogin("student");
        Category income = categoryService.createCategory("Прочее", CategoryType.INCOME);
        Category expense = categoryService.createCategory("Прочее", CategoryType.EXPENSE);
        financeService.addIncome(income.getId(), new BigDecimal("100"), "");
        financeService.addExpense(expense.getId(), new BigDecimal("25"), "");
        budgetService.setBudget(expense.getId(), new BigDecimal("50"));

        FinancialReport report = service.generateReport();

        CategoryReport incomeReport = report.getIncomeByCategory().get(0);
        CategoryReport expenseReport = report.getExpensesByCategory().get(0);
        assertEquals(income.getId(), incomeReport.getCategory().getId());
        assertEquals(expense.getId(), expenseReport.getCategory().getId());
        assertAmount("100.00", incomeReport.getTotalAmount());
        assertAmount("25.00", expenseReport.getTotalAmount());
        assertTrue(incomeReport.getBudgetLimit().isEmpty());
        assertTrue(incomeReport.getRemainingBudget().isEmpty());
        assertAmount("25.00", expenseReport.getRemainingBudget().orElseThrow());
    }

    @Test
    void distinguishesMissingBudgetFromZeroLimitWithExistingExpenses() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        financeService.addExpense(food.getId(), new BigDecimal("12.30"), "");
        financeService.addExpense(taxi.getId(), new BigDecimal("5.70"), "");
        budgetService.setBudget(taxi.getId(), BigDecimal.ZERO);

        FinancialReport report = service.generateReport();

        CategoryReport withoutBudget = findCategory(report.getExpensesByCategory(), food.getId());
        assertAmount("12.30", withoutBudget.getTotalAmount());
        assertTrue(withoutBudget.getBudgetLimit().isEmpty());
        assertTrue(withoutBudget.getRemainingBudget().isEmpty());
        CategoryReport zeroBudget = findCategory(report.getExpensesByCategory(), taxi.getId());
        assertAmount("0.00", zeroBudget.getBudgetLimit().orElseThrow());
        assertAmount("-5.70", zeroBudget.getRemainingBudget().orElseThrow());
    }

    @Test
    void preservesSnapshotAfterTransactionsBudgetChangeRenameAndNewCategory() {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addIncome(salary.getId(), new BigDecimal("100"), "");
        financeService.addExpense(food.getId(), new BigDecimal("30"), "");
        budgetService.setBudget(food.getId(), new BigDecimal("100"));
        FinancialReport before = service.generateReport();

        financeService.addExpense(food.getId(), new BigDecimal("20"), "");
        budgetService.setBudget(food.getId(), new BigDecimal("50"));
        categoryService.renameCategory(food.getId(), "Продукты");
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        financeService.addExpense(taxi.getId(), new BigDecimal("5"), "");
        FinancialReport after = service.generateReport();

        assertAmount("30.00", before.getTotalExpenses());
        assertAmount("70.00", before.getBalance());
        assertEquals(1, before.getExpensesByCategory().size());
        CategoryReport oldFood = before.getExpensesByCategory().get(0);
        assertEquals("Еда", oldFood.getCategory().getName());
        assertAmount("30.00", oldFood.getTotalAmount());
        assertAmount("100.00", oldFood.getBudgetLimit().orElseThrow());
        assertAmount("70.00", oldFood.getRemainingBudget().orElseThrow());
        assertAmount("55.00", after.getTotalExpenses());
        assertAmount("45.00", after.getBalance());
        assertEquals(2, after.getExpensesByCategory().size());
        CategoryReport newFood = findCategory(after.getExpensesByCategory(), food.getId());
        assertEquals("Продукты", newFood.getCategory().getName());
        assertAmount("50.00", newFood.getTotalAmount());
        assertAmount("50.00", newFood.getBudgetLimit().orElseThrow());
        assertAmount("0.00", newFood.getRemainingBudget().orElseThrow());
    }

    @Test
    void returnsUnmodifiableCategoryLists() {
        User user = registerAndLogin("student");
        categoryService.createCategory("Зарплата", CategoryType.INCOME);
        categoryService.createCategory("Еда", CategoryType.EXPENSE);
        FinancialReport report = service.generateReport();

        assertThrows(
                UnsupportedOperationException.class, () -> report.getIncomeByCategory().clear());
        assertThrows(
                UnsupportedOperationException.class, () -> report.getExpensesByCategory().clear());
        assertEquals(1, report.getIncomeByCategory().size());
        assertEquals(1, report.getExpensesByCategory().size());
        assertEquals(2, walletRepository.getOrCreate(user.getId()).getCategories().size());
    }

    @Test
    void usesCurrentSessionWhenSwitchingUsers() {
        registerAndLogin("alice");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addIncome(salary.getId(), new BigDecimal("100"), "");
        financeService.addExpense(food.getId(), new BigDecimal("30"), "");
        budgetService.setBudget(food.getId(), new BigDecimal("70"));
        FinancialReport aliceReport = service.generateReport();
        authenticationService.logout();
        registerAndLogin("bob");
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        financeService.addExpense(taxi.getId(), new BigDecimal("10"), "");
        budgetService.setBudget(taxi.getId(), new BigDecimal("5"));

        FinancialReport bobReport = service.generateReport();
        authenticationService.logout();
        authenticationService.login("alice", password());
        FinancialReport restoredAliceReport = service.generateReport();

        assertAmount("70.00", aliceReport.getBalance());
        assertAmount("0.00", bobReport.getTotalIncome());
        assertAmount("10.00", bobReport.getTotalExpenses());
        assertAmount("-10.00", bobReport.getBalance());
        assertTrue(bobReport.getIncomeByCategory().isEmpty());
        assertEquals(1, bobReport.getExpensesByCategory().size());
        assertEquals(taxi.getId(), bobReport.getExpensesByCategory().get(0).getCategory().getId());
        assertAmount(
                "-5.00",
                bobReport.getExpensesByCategory().get(0).getRemainingBudget().orElseThrow());
        assertAmount("70.00", restoredAliceReport.getBalance());
        assertEquals(
                food.getId(),
                restoredAliceReport.getExpensesByCategory().get(0).getCategory().getId());
        assertAmount(
                "40.00",
                restoredAliceReport
                        .getExpensesByCategory()
                        .get(0)
                        .getRemainingBudget()
                        .orElseThrow());
    }

    @ParameterizedTest
    @CsvSource({"0, 5.55, -5.55", "5.55, 5.55, 0.00"})
    void preservesNegativeAndZeroBalance(String income, String expenses, String balance) {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        if (new BigDecimal(income).compareTo(BigDecimal.ZERO) > 0) {
            financeService.addIncome(salary.getId(), new BigDecimal(income), "");
        }
        financeService.addExpense(food.getId(), new BigDecimal(expenses), "");

        FinancialReport report = service.generateReport();

        assertAmount(income, report.getTotalIncome());
        assertAmount(expenses, report.getTotalExpenses());
        assertAmount(balance, report.getBalance());
        assertTrue(report.hasTransactions());
    }

    private CategoryReport findCategory(List<CategoryReport> categories, UUID categoryId) {
        for (CategoryReport categoryReport : categories) {
            if (categoryReport.getCategory().getId().equals(categoryId)) {
                return categoryReport;
            }
        }
        throw new AssertionError("Категория отсутствует в отчёте: " + categoryId);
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
