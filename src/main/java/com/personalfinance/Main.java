package com.personalfinance;

import com.personalfinance.cli.ConsoleApplication;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.security.PasswordHasher;
import com.personalfinance.service.AuthenticationService;

import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        UserRepository userRepository = new InMemoryUserRepository();
        PasswordHasher passwordHasher = new PasswordHasher();
        AuthenticationService authenticationService = new AuthenticationService(userRepository, passwordHasher);

        try (Scanner scanner = new Scanner(System.in)) {
            ConsoleApplication application = new ConsoleApplication(scanner, System.out, authenticationService);
            application.run();
        }
    }
}
