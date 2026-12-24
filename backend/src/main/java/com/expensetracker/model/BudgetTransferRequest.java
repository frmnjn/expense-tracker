package com.expensetracker.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record BudgetTransferRequest(
        @JsonProperty("dateTime") String dateTime,
        @JsonProperty("fromBudget") String fromBudget,
        @JsonProperty("toBudget") String toBudget,
        @JsonProperty("amount") Long amount,
        @JsonProperty("description") String description) {
}
