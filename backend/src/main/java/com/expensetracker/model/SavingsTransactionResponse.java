package com.expensetracker.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SavingsTransactionResponse(
        @JsonProperty("id") String id,
        @JsonProperty("dateTime") String dateTime,
        @JsonProperty("savings") String savings,
        @JsonProperty("type") String type,
        @JsonProperty("amount") Long amount,
        @JsonProperty("description") String description,
        @JsonProperty("deletedAt") String deletedAt) {

    public SavingsTransactionResponse(String id, String dateTime, String savings, String type,
                                      Long amount, String description) {
        this(id, dateTime, savings, type, amount, description, null);
    }
}
