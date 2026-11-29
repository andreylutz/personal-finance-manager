package com.personalfinance.cli;

import com.personalfinance.service.AlertService;
import com.personalfinance.service.FinancialAlert;
import java.io.PrintStream;

final class AlertPrinter {
    private final AlertService service;
    private final PrintStream output;

    AlertPrinter(AlertService service, PrintStream output) {
        this.service = service;
        this.output = output;
    }

    void show() {
        for (FinancialAlert alert : service.checkAlerts()) {
            String message =
                    switch (alert.getType()) {
                        case BUDGET_THRESHOLD_REACHED ->
                                "Использовано не менее 80% бюджета категории «"
                                        + alert.getCategory().orElseThrow().getName()
                                        + "».";
                        case BUDGET_EXCEEDED ->
                                "Превышен бюджет категории «"
                                        + alert.getCategory().orElseThrow().getName()
                                        + "».";
                        case EXPENSES_EXCEED_INCOME -> "Общие расходы превышают доходы.";
                        case ZERO_BALANCE -> "Баланс кошелька равен нулю.";
                    };
            output.println("Предупреждение: " + message);
        }
    }
}
