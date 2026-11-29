package com.personalfinance.cli;

import java.io.PrintStream;
import java.util.Scanner;

final class ConsoleInput {
    private final Scanner scanner;
    private final PrintStream output;

    ConsoleInput(Scanner scanner, PrintStream output) {
        this.scanner = scanner;
        this.output = output;
    }

    String readLine(String prompt) {
        output.print(prompt);
        output.flush();
        if (!scanner.hasNextLine()) {
            output.println();
            output.println("Ввод завершён.");
            return null;
        }
        return scanner.nextLine();
    }
}
