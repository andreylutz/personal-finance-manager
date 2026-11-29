package com.personalfinance.cli;

import java.io.PrintStream;
import java.util.Scanner;

public class ConsoleApplication {
    private final Scanner scanner;
    private final PrintStream output;

    public ConsoleApplication(Scanner scanner, PrintStream output) {
        this.scanner = scanner;
        this.output = output;
    }

    public void run() {
        output.println("Personal Finance Manager");
        output.println("Введите help для списка команд.");

        while (true) {
            output.print("> ");
            output.flush();

            if (!scanner.hasNextLine()) {
                output.println();
                return;
            }

            String command = scanner.nextLine().trim();
            switch (command) {
                case "help" -> showHelp();
                case "exit" -> {
                    output.println("До свидания!");
                    return;
                }
                default -> output.println("Неизвестная команда. Введите help для списка команд.");
            }
        }
    }

    private void showHelp() {
        output.println("Доступные команды:");
        output.println("  help — показать справку");
        output.println("  exit — завершить приложение");
    }
}
