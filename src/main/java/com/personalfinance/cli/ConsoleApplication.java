package com.personalfinance.cli;

import com.personalfinance.domain.model.User;
import com.personalfinance.service.AuthenticationService;

import java.io.PrintStream;
import java.util.Arrays;
import java.util.Scanner;

public class ConsoleApplication {
    private final Scanner scanner;
    private final PrintStream output;
    private final AuthenticationService authenticationService;

    public ConsoleApplication(Scanner scanner, PrintStream output, AuthenticationService authenticationService) {
        this.scanner = scanner;
        this.output = output;
        this.authenticationService = authenticationService;
    }

    public void run() {
        output.println("Personal Finance Manager");
        output.println("Введите help для списка команд.");

        try {
            runCommandLoop();
        } finally {
            if (authenticationService.getCurrentUser().isPresent()) {
                authenticationService.logout();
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
                    case "logout" -> {
                        authenticationService.logout();
                        output.println("Вы вышли из аккаунта.");
                    }
                    case "exit" -> {
                        output.println("До свидания!");
                        return;
                    }
                    default -> output.println("Неизвестная команда. Введите help для списка команд.");
                }
            } catch (IllegalArgumentException | IllegalStateException exception) {
                output.println("Ошибка: " + exception.getMessage());
            }
        }
    }

    /**
     * Возвращает false при завершении ввода, чтобы остановить цикл команд.
     */
    private boolean handleAuthentication(String command) {
        if (authenticationService.getCurrentUser().isPresent()) {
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
                User user = authenticationService.register(login, password);
                output.println("Пользователь " + user.getLogin() + " зарегистрирован. Войдите командой login.");
            } else {
                User user = authenticationService.login(login, password);
                output.println("Вход выполнен: " + user.getLogin() + ".");
            }
            return true;
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private String readLine(String prompt) {
        output.print(prompt);
        output.flush();
        if (!scanner.hasNextLine()) {
            output.println();
            output.println("Ввод завершён.");
            return null;
        }
        return scanner.nextLine();
    }

    private void showHelp() {
        output.println("Доступные команды:");
        output.println("  help — показать справку");
        output.println("  register — зарегистрировать пользователя");
        output.println("  login — войти в аккаунт");
        output.println("  logout — выйти из аккаунта");
        output.println("  exit — завершить приложение");
    }
}
