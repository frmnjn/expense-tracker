package com.expensetracker.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SavingsRequest(
        @JsonProperty("name") String name,
        @JsonProperty("balance") Long balance) {
}
