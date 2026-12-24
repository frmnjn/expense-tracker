package com.expensetracker.data;

import java.time.LocalDateTime;

public record SavingsTransactionData(
        String id,
        long savingsId,
        String savingsName,
        String type,
        long amount,
        LocalDateTime dateTime) {
}
