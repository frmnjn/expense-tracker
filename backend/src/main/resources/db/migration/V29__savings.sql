CREATE TABLE savings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE,
    balance BIGINT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE savings_transactions (
    id VARCHAR(36) PRIMARY KEY,
    savings_id BIGINT NOT NULL,
    date_time DATETIME NOT NULL,
    period VARCHAR(64) NOT NULL,
    period_start DATE NOT NULL,
    type VARCHAR(16) NOT NULL,
    amount BIGINT NOT NULL,
    description VARCHAR(255) NULL,
    deleted_at DATETIME NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_savings_transactions_savings FOREIGN KEY (savings_id) REFERENCES savings(id),
    CONSTRAINT chk_savings_transactions_type CHECK (type IN ('DEPOSIT', 'WITHDRAW')),
    CONSTRAINT chk_savings_transactions_amount CHECK (amount > 0),
    INDEX idx_savings_transactions_savings (savings_id),
    INDEX idx_savings_transactions_period (period),
    INDEX idx_savings_transactions_date_time (date_time)
);
