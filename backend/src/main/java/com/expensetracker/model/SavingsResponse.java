package com.expensetracker.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SavingsResponse(
        @JsonProperty("id") Long id,
        @JsonProperty("name") String name,
        @JsonProperty("balance") long balance) {
}
