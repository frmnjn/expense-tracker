package com.expensetracker.data;

import com.expensetracker.model.SavingsResponse;
import com.expensetracker.model.SavingsTransactionResponse;
import com.expensetracker.service.PeriodSheetName;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Repository
public class SavingsRepository {

    private static final DateTimeFormatter SQL_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbcTemplate;

    public SavingsRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<SavingsResponse> findActive() {
        return jdbcTemplate.query(
                "SELECT id, name, balance, target FROM savings WHERE is_active = TRUE ORDER BY name",
                (rs, rowNum) -> new SavingsResponse(
                        rs.getLong("id"), rs.getString("name"), rs.getLong("balance"), readTarget(rs)));
    }

    /**
     * Seluruh tabungan (termasuk yang sudah dihapus) dengan saldo pada saat
     * {@code cutoffExclusive}, direkonstruksi dari saldo tersimpan dan ledger
     * setelah cutoff. Dipakai untuk report periode lama.
     */
    public List<SavingsResponse> findAt(LocalDateTime cutoffExclusive) {
        String cutoff = cutoffExclusive.format(SQL_DATE_TIME);
        return jdbcTemplate.query(
                "SELECT s.id, s.name, s.target, s.balance "
                        + "- COALESCE((SELECT SUM(t.amount) FROM savings_transactions t "
                        + "WHERE t.savings_id = s.id AND t.deleted_at IS NULL "
                        + "AND t.type = 'DEPOSIT' AND t.date_time >= ?), 0) "
                        + "+ COALESCE((SELECT SUM(t.amount) FROM savings_transactions t "
                        + "WHERE t.savings_id = s.id AND t.deleted_at IS NULL "
                        + "AND t.type = 'WITHDRAW' AND t.date_time >= ?), 0) AS balance "
                        + "FROM savings s ORDER BY s.name",
                (rs, rowNum) -> new SavingsResponse(
                        rs.getLong("id"), rs.getString("name"), rs.getLong("balance"), readTarget(rs)),
                cutoff, cutoff);
    }

    public Optional<SavingsData> findActiveById(long id) {
        return jdbcTemplate.query(
                "SELECT id, name, balance, is_active FROM savings WHERE id = ? AND is_active = TRUE",
                (rs, rowNum) -> mapSavings(rs),
                id).stream().findFirst();
    }

    public long create(String name, long balance, Long target) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        try {
            jdbcTemplate.update(connection -> {
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO savings (name, balance, target, is_active) VALUES (?, ?, ?, TRUE)",
                        Statement.RETURN_GENERATED_KEYS);
                statement.setString(1, name);
                statement.setLong(2, balance);
                statement.setObject(3, target);
                return statement;
            }, keyHolder);
        } catch (DuplicateKeyException e) {
            throw new IllegalStateException("Savings already exists: " + name, e);
        }
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Failed to read new savings id");
        }
        return key.longValue();
    }

    public boolean updateName(long id, String name) {
        try {
            return jdbcTemplate.update(
                    "UPDATE savings SET name = ? WHERE id = ? AND is_active = TRUE",
                    name, id) > 0;
        } catch (DuplicateKeyException e) {
            throw new IllegalStateException("Savings already exists: " + name, e);
        }
    }

    public void updateTarget(long id, Long target) {
        jdbcTemplate.update(
                "UPDATE savings SET target = ? WHERE id = ? AND is_active = TRUE",
                target, id);
    }

    public void increaseBalance(long id, long amount) {
        int updated = jdbcTemplate.update(
                "UPDATE savings SET balance = balance + ? WHERE id = ? AND is_active = TRUE",
                amount, id);
        if (updated == 0) {
            throw new IllegalStateException("Savings not found: " + id);
        }
    }

    public boolean decreaseBalance(long id, long amount) {
        return jdbcTemplate.update(
                "UPDATE savings SET balance = balance - ? "
                        + "WHERE id = ? AND is_active = TRUE AND balance >= ?",
                amount, id, amount) > 0;
    }

    public boolean softDelete(long id) {
        return jdbcTemplate.update(
                "UPDATE savings SET name = CONCAT('DELETED_', LEFT(name, 200), '_', id), is_active = FALSE "
                        + "WHERE id = ? AND is_active = TRUE",
                id) > 0;
    }

    public void insertTransaction(String id, long savingsId, LocalDateTime dateTime, String period,
                                  LocalDate periodStart, String type, long amount, String description) {
        jdbcTemplate.update(
                "INSERT INTO savings_transactions "
                        + "(id, savings_id, date_time, period, period_start, type, amount, description) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, savingsId, dateTime, period, periodStart, type, amount,
                description == null ? "" : description);
    }

    public List<SavingsTransactionResponse> findTransactionsBySavingsId(long savingsId, String period) {
        if (period == null || period.isBlank()) {
            return jdbcTemplate.query(
                    "SELECT st.id, st.date_time, s.name AS savings_name, st.type, st.amount, "
                            + "st.description, st.deleted_at FROM savings_transactions st "
                            + "JOIN savings s ON s.id = st.savings_id WHERE st.savings_id = ? "
                            + "ORDER BY st.date_time DESC, st.created_at DESC",
                    this::mapTransaction,
                    savingsId);
        }
        return jdbcTemplate.query(
                "SELECT st.id, st.date_time, s.name AS savings_name, st.type, st.amount, "
                        + "st.description, st.deleted_at FROM savings_transactions st "
                        + "JOIN savings s ON s.id = st.savings_id "
                        + "WHERE st.savings_id = ? AND st.period = ? "
                        + "ORDER BY st.date_time DESC, st.created_at DESC",
                this::mapTransaction,
                savingsId, period);
    }

    public Optional<SavingsTransactionData> findTransactionById(String id) {
        return jdbcTemplate.query(
                "SELECT st.id, st.savings_id, s.name AS savings_name, st.type, st.amount, st.date_time "
                        + "FROM savings_transactions st JOIN savings s ON s.id = st.savings_id "
                        + "WHERE st.id = ? AND st.deleted_at IS NULL",
                (rs, rowNum) -> new SavingsTransactionData(
                        rs.getString("id"),
                        rs.getLong("savings_id"),
                        rs.getString("savings_name"),
                        rs.getString("type"),
                        rs.getLong("amount"),
                        rs.getObject("date_time", LocalDateTime.class)),
                id).stream().findFirst();
    }

    public void softDeleteTransaction(String id, LocalDateTime deletedAt) {
        jdbcTemplate.update(
                "UPDATE savings_transactions SET deleted_at = ? WHERE id = ? AND deleted_at IS NULL",
                deletedAt, id);
    }

    public List<SavingsTransactionResponse> findTransactionsByDateRange(LocalDateTime from,
                                                                        LocalDateTime toExclusive) {
        return jdbcTemplate.query(
                "SELECT st.id, st.date_time, s.name AS savings_name, st.type, st.amount, "
                        + "st.description, st.deleted_at FROM savings_transactions st "
                        + "JOIN savings s ON s.id = st.savings_id "
                        + "WHERE st.date_time >= ? AND st.date_time < ? "
                        + "ORDER BY st.date_time ASC, st.created_at ASC",
                this::mapTransaction,
                from, toExclusive);
    }

    private static Long readTarget(ResultSet rs) throws SQLException {
        return rs.getObject("target", Long.class);
    }

    private SavingsData mapSavings(ResultSet rs) throws SQLException {
        return new SavingsData(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getLong("balance"),
                rs.getBoolean("is_active"));
    }

    private SavingsTransactionResponse mapTransaction(ResultSet rs, int rowNum) throws SQLException {
        LocalDateTime dateTime = rs.getObject("date_time", LocalDateTime.class);
        LocalDateTime deletedAt = rs.getObject("deleted_at", LocalDateTime.class);
        return new SavingsTransactionResponse(
                rs.getString("id"),
                dateTime == null ? "" : dateTime.format(PeriodSheetName.FORMATTER),
                rs.getString("savings_name"),
                rs.getString("type"),
                rs.getLong("amount"),
                rs.getString("description"),
                deletedAt == null ? null : deletedAt.format(PeriodSheetName.FORMATTER));
    }
}
