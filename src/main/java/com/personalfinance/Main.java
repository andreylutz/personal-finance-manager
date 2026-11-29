package com.personalfinance;

import com.personalfinance.cli.ConsoleApplication;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.infrastructure.memory.InMemoryWalletRepository;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.repository.WalletRepository;
import com.personalfinance.security.PasswordHasher;
import com.personalfinance.service.AlertService;
import com.personalfinance.service.AuthenticationService;
import com.personalfinance.service.BudgetService;
import com.personalfinance.service.CategoryService;
import com.personalfinance.service.FinanceService;
import com.personalfinance.service.ReportService;

import java.time.Clock;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        UserRepository userRepository = new InMemoryUserRepository();
        PasswordHasher passwordHasher = new PasswordHasher();
        AuthenticationService authenticationService = new AuthenticationService(userRepository, passwordHasher);
        WalletRepository walletRepository = new InMemoryWalletRepository();
        CategoryService categoryService = new CategoryService(authenticationService, walletRepository);
        FinanceService financeService = new FinanceService(
                authenticationService, walletRepository, Clock.systemDefaultZone());
        BudgetService budgetService = new BudgetService(authenticationService, walletRepository);
        ReportService reportService = new ReportService(authenticationService, walletRepository);
        AlertService alertService = new AlertService(authenticationService, reportService);

        try (Scanner scanner = new Scanner(System.in)) {
            ConsoleApplication application = new ConsoleApplication(
                    scanner, System.out, authenticationService, categoryService, financeService,
                    budgetService, reportService, alertService);
            application.run();
        }
    }
}
