package com.expensetracker.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SavingsTransactionRequest(
        @JsonProperty("type") String type,
        @JsonProperty("amount") Long amount,
        @JsonProperty("dateTime") String dateTime,
        @JsonProperty("description") String description) {
}
