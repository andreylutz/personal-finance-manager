package com.personalfinance;

import com.personalfinance.cli.ConsoleApplication;
import com.personalfinance.infrastructure.persistence.JsonFinancialDataStorage;
import com.personalfinance.infrastructure.persistence.JsonUserStorage;
import com.personalfinance.infrastructure.persistence.JsonWalletStorage;
import com.personalfinance.infrastructure.persistence.PersistenceException;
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
import java.nio.file.Path;
import java.time.Clock;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        try {
            Path dataDirectory = Path.of("data");
            UserRepository userRepository =
                    new PersistentUserRepository(new JsonUserStorage(dataDirectory));
            WalletRepository walletRepository =
                    new PersistentWalletRepository(new JsonWalletStorage(dataDirectory));
            PasswordHasher passwordHasher = new PasswordHasher();
            AuthenticationService authenticationService =
                    new AuthenticationService(userRepository, passwordHasher);
            SessionService sessionService =
                    new SessionService(authenticationService, walletRepository);
            CategoryService categoryService =
                    new CategoryService(authenticationService, walletRepository);
            FinanceService financeService =
                    new FinanceService(
                            authenticationService, walletRepository, Clock.systemDefaultZone());
            BudgetService budgetService =
                    new BudgetService(authenticationService, walletRepository);
            ReportService reportService =
                    new ReportService(authenticationService, walletRepository);
            AlertService alertService = new AlertService(authenticationService, reportService);
            TransferService transferService =
                    new TransferService(
                            authenticationService,
                            userRepository,
                            walletRepository,
                            Clock.systemDefaultZone());
            DataExchangeService dataExchangeService =
                    new DataExchangeService(
                            authenticationService,
                            walletRepository,
                            new JsonFinancialDataStorage(dataDirectory));

            try (Scanner scanner = new Scanner(System.in)) {
                ConsoleApplication application =
                        new ConsoleApplication(
                                scanner,
                                System.out,
                                sessionService,
                                categoryService,
                                financeService,
                                budgetService,
                                reportService,
                                alertService,
                                transferService,
                                dataExchangeService);
                application.run();
            }
        } catch (PersistenceException exception) {
            System.err.println("Ошибка хранения: " + exception.getMessage());
            System.err.println("Приложение завершено с ошибкой.");
            System.exit(1);
        }
    }
}
