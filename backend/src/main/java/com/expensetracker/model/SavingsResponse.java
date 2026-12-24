package com.expensetracker.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SavingsResponse(
        @JsonProperty("id") Long id,
        @JsonProperty("name") String name,
        @JsonProperty("balance") long balance,
        @JsonProperty("target") Long target) {

    public SavingsResponse(Long id, String name, long balance) {
        this(id, name, balance, null);
    }
}
