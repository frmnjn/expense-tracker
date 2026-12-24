package com.expensetracker.data;

import com.expensetracker.model.BudgetTransferResponse;
import com.expensetracker.service.PeriodSheetName;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class BudgetTransferRepository {

    private final JdbcTemplate jdbcTemplate;

    public BudgetTransferRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(String id, LocalDateTime dateTime, long fromBudgetId, long toBudgetId,
                       long amount, String description) {
        jdbcTemplate.update(
                "INSERT INTO budget_transfers "
                        + "(id, date_time, from_budget_id, to_budget_id, amount, description) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                id, dateTime, fromBudgetId, toBudgetId, amount, description == null ? "" : description);
    }

    public List<BudgetTransferResponse> getTransfers() {
        return jdbcTemplate.query(
                "SELECT tr.id, tr.date_time, fb.name AS from_budget_name, tb.name AS to_budget_name, "
                        + "tr.amount, tr.description, tr.deleted_at "
                        + "FROM budget_transfers tr "
                        + "JOIN budgets fb ON fb.id = tr.from_budget_id "
                        + "JOIN budgets tb ON tb.id = tr.to_budget_id "
                        + "ORDER BY tr.date_time DESC",
                this::mapRow);
    }

    public Optional<BudgetTransferData> findById(String id) {
        return jdbcTemplate.query(
                "SELECT tr.id, fb.name AS from_budget_name, tb.name AS to_budget_name, tr.amount, tr.date_time "
                        + "FROM budget_transfers tr "
                        + "JOIN budgets fb ON fb.id = tr.from_budget_id "
                        + "JOIN budgets tb ON tb.id = tr.to_budget_id "
                        + "WHERE tr.id = ? AND tr.deleted_at IS NULL",
                (rs, rowNum) -> new BudgetTransferData(
                        rs.getString("id"),
                        rs.getString("from_budget_name"),
                        rs.getString("to_budget_name"),
                        rs.getLong("amount"),
                        rs.getObject("date_time", LocalDateTime.class)),
                id).stream().findFirst();
    }

    public void softDeleteById(String id, LocalDateTime deletedAt) {
        jdbcTemplate.update(
                "UPDATE budget_transfers SET deleted_at = ? WHERE id = ? AND deleted_at IS NULL",
                deletedAt, id);
    }

    public List<BudgetTransferResponse> findByDateRange(LocalDateTime from, LocalDateTime toExclusive) {
        return jdbcTemplate.query(
                "SELECT tr.id, tr.date_time, fb.name AS from_budget_name, tb.name AS to_budget_name, "
                        + "tr.amount, tr.description, tr.deleted_at "
                        + "FROM budget_transfers tr "
                        + "JOIN budgets fb ON fb.id = tr.from_budget_id "
                        + "JOIN budgets tb ON tb.id = tr.to_budget_id "
                        + "WHERE tr.date_time >= ? AND tr.date_time < ? ORDER BY tr.date_time ASC",
                this::mapRow,
                from, toExclusive);
    }

    private BudgetTransferResponse mapRow(ResultSet rs, int rowNum) throws SQLException {
        LocalDateTime dateTime = rs.getObject("date_time", LocalDateTime.class);
        LocalDateTime deletedAt = rs.getObject("deleted_at", LocalDateTime.class);
        return new BudgetTransferResponse(
                rs.getString("id"),
                dateTime == null ? "" : dateTime.format(PeriodSheetName.FORMATTER),
                rs.getString("from_budget_name"),
                rs.getString("to_budget_name"),
                rs.getLong("amount"),
                rs.getString("description"),
                deletedAt == null ? null : deletedAt.format(PeriodSheetName.FORMATTER));
    }
}
