package com.expensetracker.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record BudgetTransferResponse(
        @JsonProperty("id") String id,
        @JsonProperty("dateTime") String dateTime,
        @JsonProperty("fromBudget") String fromBudget,
        @JsonProperty("toBudget") String toBudget,
        @JsonProperty("amount") Long amount,
        @JsonProperty("description") String description,
        @JsonProperty("deletedAt") String deletedAt) {

    public BudgetTransferResponse(String id, String dateTime, String fromBudget, String toBudget,
                                  Long amount, String description) {
        this(id, dateTime, fromBudget, toBudget, amount, description, null);
    }
}
