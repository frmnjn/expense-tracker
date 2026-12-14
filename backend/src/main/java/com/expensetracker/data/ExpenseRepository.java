package com.expensetracker.data;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import com.expensetracker.service.PeriodSheetName;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class ExpenseRepository {

    private static final String SELECT_COLS =
            "SELECT e.id, e.period, e.date_time, e.name, b.name AS budget_name, c.name AS category_name, "
                    + "e.amount, e.description, e.deleted, "
                    + "e.invoice_id, inv.photo_path AS inv_photo_path, inv.original_name AS inv_original_name, "
                    + "e.voice_note_id "
                    + "FROM expenses e JOIN budgets b ON b.id = e.budget_id "
                    + "LEFT JOIN categories c ON c.id = e.category_id "
                    + "LEFT JOIN invoices inv ON inv.id = e.invoice_id ";

    private final JdbcTemplate jdbcTemplate;

    public ExpenseRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(String id, String period, LocalDate periodStart, LocalDateTime dateTime,
                       long budgetId, Long categoryId, String name, long amount, String description) {
        jdbcTemplate.update(
                "INSERT INTO expenses (id, period, period_start, date_time, budget_id, category_id, name, amount, description, deleted) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE)",
                id, period, periodStart, dateTime, budgetId, categoryId, name, amount,
                description == null ? "" : description);
    }

    public List<ExpenseData> getExpenses(String period) {
        return jdbcTemplate.query(
                SELECT_COLS + "WHERE e.period = ? AND e.deleted = FALSE "
                        + "ORDER BY e.date_time DESC, e.created_at ASC, e.id",
                this::mapRow,
                period);
    }

    public List<ExpenseData> findByInvoiceId(String invoiceId) {
        return jdbcTemplate.query(
                SELECT_COLS + "WHERE e.invoice_id = ? AND e.deleted = FALSE "
                        + "ORDER BY e.created_at ASC, e.id",
                this::mapRow,
                invoiceId);
    }

    public List<ExpenseData> findByVoiceNoteId(String voiceNoteId) {
        return jdbcTemplate.query(
                SELECT_COLS + "WHERE e.voice_note_id = ? AND e.deleted = FALSE "
                        + "ORDER BY e.created_at ASC, e.id",
                this::mapRow,
                voiceNoteId);
    }

    public List<String> findBudgetNamesWithExpenses(LocalDateTime startInclusive, LocalDateTime endExclusive) {
        return jdbcTemplate.query(
                "SELECT DISTINCT b.name FROM expenses e JOIN budgets b ON b.id = e.budget_id "
                        + "WHERE e.deleted = FALSE AND e.date_time >= ? AND e.date_time < ?",
                (rs, rowNum) -> rs.getString(1),
                startInclusive, endExclusive);
    }

    /** Expense aktif dengan nominal persis sama pada satu periode (untuk deteksi duplikat). */
    public List<ExpenseData> findByPeriodAndAmount(String period, long amount) {
        return jdbcTemplate.query(
                SELECT_COLS + "WHERE e.period = ? AND e.amount = ? AND e.deleted = FALSE "
                        + "ORDER BY e.date_time DESC, e.id",
                this::mapRow,
                period, amount);
    }

    public List<String> getPeriods() {
        return jdbcTemplate.query(
                "SELECT period FROM expenses WHERE deleted = FALSE GROUP BY period ORDER BY MAX(period_start) DESC",
                (rs, rowNum) -> rs.getString("period"));
    }

    public ExpenseData findById(String id) {
        List<ExpenseData> rows = jdbcTemplate.query(
                SELECT_COLS + "WHERE e.id = ? AND e.deleted = FALSE",
                this::mapRow,
                id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public void update(String id, String period, LocalDate periodStart, LocalDateTime dateTime,
                       long budgetId, Long categoryId, String name, long amount, String description) {
        jdbcTemplate.update(
                "UPDATE expenses SET period = ?, period_start = ?, date_time = ?, budget_id = ?, category_id = ?, name = ?, amount = ?, description = ? "
                        + "WHERE id = ?",
                period, periodStart, dateTime, budgetId, categoryId, name,
                amount, description == null ? "" : description, id);
    }

    public List<PeriodDateRow> findAllPeriodDates() {
        return jdbcTemplate.query(
                "SELECT id, DATE(date_time) AS period_date FROM expenses",
                (rs, rowNum) -> new PeriodDateRow(rs.getString("id"), rs.getDate("period_date").toLocalDate()));
    }

    public void updatePeriod(String id, String period, LocalDate periodStart) {
        jdbcTemplate.update("UPDATE expenses SET period = ?, period_start = ? WHERE id = ?",
                period, periodStart, id);
    }

    public void softDelete(String id) {
        jdbcTemplate.update("UPDATE expenses SET deleted = TRUE WHERE id = ? AND deleted = FALSE", id);
    }

    public void attachInvoice(String id, String invoiceId) {
        jdbcTemplate.update("UPDATE expenses SET invoice_id = ? WHERE id = ?", invoiceId, id);
    }

    public void detachPhoto(String id) {
        jdbcTemplate.update("UPDATE expenses SET invoice_id = NULL WHERE id = ?", id);
    }

    public void attachVoiceNote(String id, String voiceNoteId) {
        jdbcTemplate.update("UPDATE expenses SET voice_note_id = ? WHERE id = ?", voiceNoteId, id);
    }

    /** Lepas referensi rekaman sebelum baris voice_notes dihapus (termasuk expense soft-deleted). */
    public void clearVoiceNoteReferences(String voiceNoteId) {
        jdbcTemplate.update("UPDATE expenses SET voice_note_id = NULL WHERE voice_note_id = ?", voiceNoteId);
    }

    public long totalForPeriod(String period) {
        List<Long> totals = jdbcTemplate.query(
                "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE period = ? AND deleted = FALSE",
                (rs, rowNum) -> rs.getLong(1),
                period);
        return totals.isEmpty() ? 0 : totals.get(0);
    }

    public int countForPeriod(String period) {
        List<Integer> counts = jdbcTemplate.query(
                "SELECT COUNT(*) FROM expenses WHERE period = ? AND deleted = FALSE",
                (rs, rowNum) -> rs.getInt(1),
                period);
        return counts.isEmpty() ? 0 : counts.get(0);
    }

    private ExpenseData mapRow(ResultSet rs, int rowNum) throws SQLException {
        String invoiceId = rs.getString("invoice_id");
        String photoPath = rs.getString("inv_photo_path");
        String photoType = null;
        if (photoPath != null) {
            photoType = photoPath.toLowerCase().endsWith(".pdf") ? "pdf" : "image";
        }
        LocalDateTime dateTime = rs.getObject("date_time", LocalDateTime.class);
        return new ExpenseData(
                rs.getString("id"),
                rs.getString("period"),
                dateTime == null ? "" : dateTime.format(PeriodSheetName.FORMATTER),
                rs.getString("name"),
                rs.getString("budget_name"),
                rs.getLong("amount"),
                rs.getString("description"),
                rs.getBoolean("deleted"),
                invoiceId != null && !invoiceId.isBlank(),
                invoiceId,
                photoType,
                rs.getString("inv_original_name"),
                rs.getString("category_name"),
                rs.getString("voice_note_id"));
    }
}
