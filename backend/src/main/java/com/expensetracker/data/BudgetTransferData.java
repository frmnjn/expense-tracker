package com.expensetracker.data;

import java.time.LocalDateTime;

public record BudgetTransferData(String id, String fromBudgetName, String toBudgetName,
                                 long amount, LocalDateTime dateTime) {
}
