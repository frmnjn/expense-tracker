package com.expensetracker.model;

import java.util.List;

public record SavingsTransactionsResponse(List<SavingsTransactionResponse> transactions) {
}
