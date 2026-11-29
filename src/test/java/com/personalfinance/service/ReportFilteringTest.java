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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReportFilteringTest {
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
    void emptySelectionAndUnboundedDatesMatchUnfilteredReport() {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addIncome(salary.getId(), new BigDecimal("100.50"), "");
        financeService.addExpense(food.getId(), new BigDecimal("30.25"), "");
        budgetService.setBudget(food.getId(), new BigDecimal("50"));

        FinancialReport full = service.generateReport();
        FinancialReport filtered = service.generateReport(Set.of(), null, null);

        assertAmount("100.50", filtered.getTotalIncome());
        assertAmount("30.25", filtered.getTotalExpenses());
        assertAmount("70.25", filtered.getBalance());
        assertEquals(full.getBalance(), filtered.getBalance());
        assertEquals(full.getIncomeByCategory().size(), filtered.getIncomeByCategory().size());
        assertEquals(
                full.getExpensesByCategory().get(0).getRemainingBudget(),
                filtered.getExpensesByCategory().get(0).getRemainingBudget());
        assertTrue(filtered.hasTransactions());
    }

    @Test
    void totalsOnlySelectedIncomeAndExpenseCategories() {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category bonus = categoryService.createCategory("Бонус", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        financeService.addIncome(salary.getId(), new BigDecimal("100"), "");
        financeService.addIncome(bonus.getId(), new BigDecimal("10"), "");
        financeService.addExpense(food.getId(), new BigDecimal("20"), "");
        financeService.addExpense(taxi.getId(), new BigDecimal("5"), "");

        FinancialReport report =
                service.generateReport(Set.of(salary.getId(), food.getId()), null, null);

        assertAmount("100.00", report.getTotalIncome());
        assertAmount("20.00", report.getTotalExpenses());
        assertAmount("80.00", report.getBalance());
        assertEquals(1, report.getIncomeByCategory().size());
        assertEquals(salary.getId(), report.getIncomeByCategory().get(0).getCategory().getId());
        assertEquals(1, report.getExpensesByCategory().size());
        assertEquals(food.getId(), report.getExpensesByCategory().get(0).getCategory().getId());
    }

    @Test
    void sumsSeveralExpenseCategoriesInWalletOrder() {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        financeService.addIncome(salary.getId(), new BigDecimal("100"), "");
        financeService.addExpense(food.getId(), new BigDecimal("20.10"), "");
        financeService.addExpense(taxi.getId(), new BigDecimal("5.20"), "");

        FinancialReport report =
                service.generateReport(Set.of(taxi.getId(), food.getId()), null, null);

        assertAmount("0.00", report.getTotalIncome());
        assertAmount("25.30", report.getTotalExpenses());
        assertAmount("-25.30", report.getBalance());
        assertTrue(report.getIncomeByCategory().isEmpty());
        assertEquals(food.getId(), report.getExpensesByCategory().get(0).getCategory().getId());
        assertEquals(taxi.getId(), report.getExpensesByCategory().get(1).getCategory().getId());
    }

    @Test
    void selectsRenamedCategoryByItsOriginalIdentifier() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addExpense(food.getId(), new BigDecimal("20"), "");
        categoryService.renameCategory(food.getId(), "Продукты");

        FinancialReport report = service.generateReport(Set.of(food.getId()), null, null);

        assertAmount("20.00", report.getTotalExpenses());
        assertEquals("Продукты", report.getExpensesByCategory().get(0).getCategory().getName());
    }

    @Test
    void includesBothWholeBoundaryDates() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        addExpenseAt(food, "10", "2026-10-31T23:59:59.999999999");
        addExpenseAt(food, "20", "2026-11-01T00:00:00");
        addExpenseAt(food, "30", "2026-11-30T23:59:59.999999999");
        addExpenseAt(food, "40", "2026-12-01T00:00:00");

        FinancialReport report =
                service.generateReport(
                        Set.of(), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertAmount("50.00", report.getTotalExpenses());
        assertAmount("-50.00", report.getBalance());
        assertAmount("50.00", report.getExpensesByCategory().get(0).getTotalAmount());
    }

    @ParameterizedTest
    @CsvSource(
            value = {
                "2026-11-15, null, 50.00", "null, 2026-11-15, 30.00",
                "2026-11-15, 2026-11-15, 20.00", "null, null, 60.00"
            },
            nullValues = "null")
    void supportsOneSidedAndSingleDayPeriods(String start, String end, String expected) {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        addExpenseAt(food, "10", "2026-11-01T12:00:00");
        addExpenseAt(food, "20", "2026-11-15T12:00:00");
        addExpenseAt(food, "30", "2026-11-30T12:00:00");

        FinancialReport report =
                service.generateReport(
                        Set.of(),
                        start == null ? null : LocalDate.parse(start),
                        end == null ? null : LocalDate.parse(end));

        assertAmount(expected, report.getTotalExpenses());
    }

    @Test
    void filtersIncomeByDateAsWellAsExpenses() {
        registerAndLogin("student");
        Category salary = categoryService.createCategory("Зарплата", CategoryType.INCOME);
        financeAt("2026-10-01T12:00:00").addIncome(salary.getId(), new BigDecimal("100"), "");
        financeAt("2026-11-01T12:00:00").addIncome(salary.getId(), new BigDecimal("20"), "");
        financeAt("2026-12-01T12:00:00").addIncome(salary.getId(), new BigDecimal("30"), "");

        FinancialReport report =
                service.generateReport(
                        Set.of(), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertAmount("20.00", report.getTotalIncome());
        assertAmount("0.00", report.getTotalExpenses());
        assertAmount("20.00", report.getBalance());
    }

    @Test
    void appliesCategoryAndDateFiltersTogetherWithoutChangingWallet() {
        User user = registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        Category taxi = categoryService.createCategory("Такси", CategoryType.EXPENSE);
        addExpenseAt(food, "10", "2026-11-01T12:00:00");
        addExpenseAt(food, "20", "2026-12-01T12:00:00");
        addExpenseAt(taxi, "30", "2026-11-01T12:00:00");

        FinancialReport report =
                service.generateReport(
                        Set.of(food.getId()),
                        LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 11, 30));

        assertAmount("10.00", report.getTotalExpenses());
        assertEquals(1, report.getExpensesByCategory().size());
        assertEquals(food.getId(), report.getExpensesByCategory().get(0).getCategory().getId());
        assertAmount("-60.00", walletRepository.getOrCreate(user.getId()).getBalance());
        assertEquals(3, walletRepository.getOrCreate(user.getId()).getHistory().size());
    }

    @Test
    void keepsBudgetsBasedOnFullHistoryWhenFilteringDates() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        addExpenseAt(food, "10", "2026-10-01T12:00:00");
        addExpenseAt(food, "20", "2026-11-01T12:00:00");
        addExpenseAt(food, "30", "2026-12-01T12:00:00");
        budgetService.setBudget(food.getId(), new BigDecimal("50"));

        FinancialReport report =
                service.generateReport(
                        Set.of(food.getId()),
                        LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 11, 30));

        CategoryReport categoryReport = report.getExpensesByCategory().get(0);
        assertAmount("20.00", categoryReport.getTotalAmount());
        assertAmount("50.00", categoryReport.getBudgetLimit().orElseThrow());
        assertAmount("-10.00", categoryReport.getRemainingBudget().orElseThrow());
    }

    @Test
    void returnsZeroAmountsAndKeepsSelectedCategoriesWhenNothingMatches() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addExpense(food.getId(), new BigDecimal("10"), "");

        FinancialReport report =
                service.generateReport(Set.of(food.getId()), LocalDate.of(2027, 1, 1), null);

        assertFalse(report.hasTransactions());
        assertAmount("0.00", report.getTotalIncome());
        assertAmount("0.00", report.getTotalExpenses());
        assertAmount("0.00", report.getBalance());
        assertEquals(1, report.getExpensesByCategory().size());
        assertAmount("0.00", report.getExpensesByCategory().get(0).getTotalAmount());
        assertTrue(report.getExpensesByCategory().get(0).getBudgetLimit().isEmpty());
    }

    @Test
    void rejectsReversedDateRangeWithoutChangingReportData() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        financeService.addExpense(food.getId(), new BigDecimal("10"), "");

        assertThrows(
                IllegalArgumentException.class,
                () ->
                        service.generateReport(
                                Set.of(food.getId()),
                                LocalDate.of(2026, 12, 1),
                                LocalDate.of(2026, 11, 1)));
        assertAmount("10.00", service.generateReport().getTotalExpenses());
    }

    @Test
    void rejectsUnknownCategoryEvenWhenOtherSelectedCategoryExists() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);

        IllegalArgumentException exception =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                service.generateReport(
                                        Set.of(food.getId(), UUID.randomUUID()), null, null));

        assertEquals("Категория не найдена в текущем кошельке.", exception.getMessage());
    }

    @Test
    void rejectsAnotherUsersCategory() {
        registerAndLogin("alice");
        Category aliceCategory = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        authenticationService.logout();
        registerAndLogin("bob");
        Category bobCategory = categoryService.createCategory("Еда", CategoryType.EXPENSE);

        assertThrows(
                IllegalArgumentException.class,
                () ->
                        service.generateReport(
                                Set.of(aliceCategory.getId(), bobCategory.getId()), null, null));
    }

    @Test
    void rejectsMissingCategorySet() {
        registerAndLogin("student");

        assertThrows(
                IllegalArgumentException.class, () -> service.generateReport(null, null, null));
    }

    @Test
    void rejectsNullIdentifierInCategorySet() {
        registerAndLogin("student");
        Set<UUID> categoryIds = new HashSet<>();
        categoryIds.add(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.generateReport(categoryIds, null, null));
    }

    @Test
    void rejectsFilteredReportWithoutAuthentication() {
        assertThrows(
                IllegalStateException.class, () -> service.generateReport(Set.of(), null, null));
    }

    @Test
    void rejectsFilteredReportAfterLogout() {
        registerAndLogin("student");
        Category food = categoryService.createCategory("Еда", CategoryType.EXPENSE);
        authenticationService.logout();

        assertThrows(
                IllegalStateException.class,
                () -> service.generateReport(Set.of(food.getId()), null, null));
    }

    private void addExpenseAt(Category category, String amount, String dateTime) {
        financeAt(dateTime).addExpense(category.getId(), new BigDecimal(amount), "");
    }

    private FinanceService financeAt(String dateTime) {
        Clock clock =
                Clock.fixed(
                        LocalDateTime.parse(dateTime).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        return new FinanceService(authenticationService, walletRepository, clock);
    }

    private User registerAndLogin(String login) {
        authenticationService.register(login, "study-password".toCharArray());
        return authenticationService.login(login, "study-password".toCharArray());
    }

    private void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
        assertEquals(2, actual.scale());
    }
}
