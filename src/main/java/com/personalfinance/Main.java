package com.personalfinance;

import com.personalfinance.cli.ConsoleApplication;

import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            ConsoleApplication application = new ConsoleApplication(scanner, System.out);
            application.run();
        }
    }
}
