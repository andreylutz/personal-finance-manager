package com.personalfinance.cli;

import com.personalfinance.service.DataExchangeService;
import com.personalfinance.service.ImportPreview;
import com.personalfinance.service.SessionService;
import com.personalfinance.service.TransferResult;
import com.personalfinance.service.TransferService;
import com.personalfinance.util.MoneyUtils;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.file.Path;

final class DataCommands {
    private final ConsoleInput input;
    private final PrintStream output;
    private final SessionService sessions;
    private final TransferService transfers;
    private final DataExchangeService exchange;
    private final AlertPrinter alerts;

    DataCommands(
            ConsoleInput input,
            PrintStream output,
            SessionService sessions,
            TransferService transfers,
            DataExchangeService exchange,
            AlertPrinter alerts) {
        this.input = input;
        this.output = output;
        this.sessions = sessions;
        this.transfers = transfers;
        this.exchange = exchange;
        this.alerts = alerts;
    }

    boolean execute(String command) {
        sessions.getCurrentUser()
                .orElseThrow(() -> new IllegalStateException("Сначала войдите в аккаунт."));
        return switch (command) {
            case "export" -> exportData();
            case "import" -> importData();
            case "transfer" -> transfer();
            default -> throw new IllegalArgumentException("Неизвестная команда данных.");
        };
    }

    private boolean exportData() {
        String path = input.readLine("Путь нового JSON-файла экспорта: ");
        if (path == null) {
            return false;
        }
        exchange.exportData(parsePath(path));
        output.println("Сводный отчёт и финансовые данные экспортированы.");
        return true;
    }

    private boolean importData() {
        String path = input.readLine("Путь JSON-файла импорта: ");
        if (path == null) {
            return false;
        }
        ImportPreview preview = exchange.previewImport(parsePath(path));
        output.println(
                "Будет заменён текущий кошелёк. Категорий: "
                        + preview.getCategoryCount()
                        + ", операций: "
                        + preview.getTransactionCount()
                        + ", баланс: "
                        + MoneyUtils.format(preview.getBalance())
                        + ".");
        String confirmation = input.readLine("Заменить кошелёк? (yes/no): ");
        if (confirmation == null) {
            return false;
        }
        if (!confirmation.strip().equalsIgnoreCase("yes")) {
            output.println("Импорт отменён.");
            return true;
        }
        exchange.applyImport(preview);
        output.println("Кошелёк заменён проверенными данными.");
        alerts.show();
        return true;
    }

    private boolean transfer() {
        String recipient = input.readLine("Логин получателя: ");
        if (recipient == null) {
            return false;
        }
        String amountInput = input.readLine("Сумма перевода: ");
        if (amountInput == null) {
            return false;
        }
        BigDecimal amount = MoneyUtils.parsePositive(amountInput);
        TransferResult result = transfers.transfer(recipient, amount);
        output.println(
                "Перевод выполнен: "
                        + MoneyUtils.format(result.getAmount())
                        + " → "
                        + result.getRecipientLogin()
                        + ". ID: "
                        + result.getTransferId());
        alerts.show();
        return true;
    }

    private Path parsePath(String input) {
        if (input.isBlank()) {
            throw new IllegalArgumentException("Путь к файлу не должен быть пустым.");
        }
        return Path.of(input.strip());
    }
}
