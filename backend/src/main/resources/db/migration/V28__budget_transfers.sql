CREATE TABLE budget_transfers (
    id VARCHAR(36) PRIMARY KEY,
    date_time DATETIME NOT NULL,
    from_budget_id BIGINT NOT NULL,
    to_budget_id BIGINT NOT NULL,
    amount BIGINT NOT NULL,
    description VARCHAR(255),
    deleted_at DATETIME NULL,
    CONSTRAINT fk_transfers_from_budget FOREIGN KEY (from_budget_id) REFERENCES budgets(id),
    CONSTRAINT fk_transfers_to_budget FOREIGN KEY (to_budget_id) REFERENCES budgets(id),
    INDEX idx_transfers_from (from_budget_id),
    INDEX idx_transfers_to (to_budget_id),
    INDEX idx_transfers_date_time (date_time)
);
