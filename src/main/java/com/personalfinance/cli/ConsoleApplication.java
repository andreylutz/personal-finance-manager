package com.personalfinance.cli;

import com.personalfinance.domain.model.Category;
import com.personalfinance.domain.model.CategoryType;
import com.personalfinance.domain.model.User;
import com.personalfinance.service.AuthenticationService;
import com.personalfinance.service.CategoryService;

import java.io.PrintStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

public class ConsoleApplication {
    private final Scanner scanner;
    private final PrintStream output;
    private final AuthenticationService authenticationService;
    private final CategoryService categoryService;

    public ConsoleApplication(Scanner scanner, PrintStream output,
                              AuthenticationService authenticationService, CategoryService categoryService) {
        this.scanner = scanner;
        this.output = output;
        this.authenticationService = authenticationService;
        this.categoryService = categoryService;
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
                    case "category add", "category list", "category rename" -> {
                        if (!handleCategories(command)) {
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

        Category renamedCategory = categoryService.renameCategory(selectedCategory.getId(), newName);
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

    private CategoryType parseCategoryType(String input) {
        return switch (input.trim().toLowerCase(Locale.ROOT)) {
            case "income" -> CategoryType.INCOME;
            case "expense" -> CategoryType.EXPENSE;
            default -> throw new IllegalArgumentException("Тип категории должен быть income или expense.");
        };
    }

    private String formatCategory(Category category) {
        String type = switch (category.getType()) {
            case INCOME -> "Доход";
            case EXPENSE -> "Расход";
        };
        return type + " — " + category.getName();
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
        output.println("  category add — создать категорию");
        output.println("  category list — показать категории");
        output.println("  category rename — переименовать категорию");
        output.println("  exit — завершить приложение");
    }
}
