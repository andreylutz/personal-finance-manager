package com.personalfinance.service;

import com.personalfinance.domain.model.User;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class AlertService {
    private static final BigDecimal BUDGET_WARNING_RATIO = new BigDecimal("0.80");

    private final AuthenticationService authenticationService;
    private final ReportService reportService;
    private final Map<UUID, Set<FinancialAlert>> activeAlertsByUser = new HashMap<>();

    public AlertService(AuthenticationService authenticationService, ReportService reportService) {
        if (authenticationService == null) {
            throw new IllegalArgumentException("Сервис авторизации не задан.");
        }
        if (reportService == null) {
            throw new IllegalArgumentException("Сервис отчётов не задан.");
        }
        this.authenticationService = authenticationService;
        this.reportService = reportService;
    }

    /**
     * Возвращает новые предупреждения по полному кошельку и запоминает его текущее состояние. После
     * устранения условия предупреждение может появиться повторно при его новом возникновении.
     */
    public List<FinancialAlert> checkAlerts() {
        User user =
                authenticationService
                        .getCurrentUser()
                        .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
        FinancialReport report = reportService.generateReport();
        List<FinancialAlert> activeAlerts = evaluateReport(report);
        Set<FinancialAlert> previousAlerts =
                activeAlertsByUser.getOrDefault(user.getId(), Set.of());
        List<FinancialAlert> newAlerts = new ArrayList<>();
        for (FinancialAlert alert : activeAlerts) {
            if (!previousAlerts.contains(alert)) {
                newAlerts.add(alert);
            }
        }
        activeAlertsByUser.put(user.getId(), Set.copyOf(activeAlerts));
        return List.copyOf(newAlerts);
    }

    private List<FinancialAlert> evaluateReport(FinancialReport report) {
        List<FinancialAlert> alerts = new ArrayList<>();
        for (CategoryReport categoryReport : report.getExpensesByCategory()) {
            if (categoryReport.getBudgetLimit().isEmpty()) {
                continue;
            }
            BigDecimal limit = categoryReport.getBudgetLimit().orElseThrow();
            BigDecimal spent = categoryReport.getTotalAmount();
            if (spent.compareTo(limit) > 0) {
                alerts.add(
                        new FinancialAlert(
                                AlertType.BUDGET_EXCEEDED, categoryReport.getCategory()));
            } else if (limit.compareTo(BigDecimal.ZERO) > 0
                    && spent.compareTo(limit.multiply(BUDGET_WARNING_RATIO)) >= 0) {
                alerts.add(
                        new FinancialAlert(
                                AlertType.BUDGET_THRESHOLD_REACHED, categoryReport.getCategory()));
            }
        }
        if (report.getTotalExpenses().compareTo(report.getTotalIncome()) > 0) {
            alerts.add(new FinancialAlert(AlertType.EXPENSES_EXCEED_INCOME, null));
        }
        if (report.hasTransactions() && report.getBalance().compareTo(BigDecimal.ZERO) == 0) {
            alerts.add(new FinancialAlert(AlertType.ZERO_BALANCE, null));
        }
        return alerts;
    }
}
