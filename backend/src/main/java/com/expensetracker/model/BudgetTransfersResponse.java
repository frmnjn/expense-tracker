package com.expensetracker.model;

import java.util.List;

public record BudgetTransfersResponse(List<BudgetTransferResponse> transfers) {
}
