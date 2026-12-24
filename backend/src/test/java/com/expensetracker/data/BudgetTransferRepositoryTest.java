package com.expensetracker.data;

import com.expensetracker.model.BudgetTransferResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BudgetTransferRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private ResultSet resultSet;

    @Test
    void getTransfers_shouldMapFromAndToBudgets() throws Exception {
        when(resultSet.getString("id")).thenReturn("tr1");
        when(resultSet.getString("from_budget_name")).thenReturn("Daily");
        when(resultSet.getString("to_budget_name")).thenReturn("Household");
        when(resultSet.getLong("amount")).thenReturn(50_000L);
        when(resultSet.getString("description")).thenReturn("Reallocate");
        when(resultSet.getObject("date_time", LocalDateTime.class))
                .thenReturn(LocalDateTime.of(2026, 10, 24, 10, 0));

        when(jdbcTemplate.query(anyString(), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    RowMapper<BudgetTransferResponse> mapper = (RowMapper<BudgetTransferResponse>) invocation.getArgument(1);
                    return List.of(mapper.mapRow(resultSet, 0));
                });

        List<BudgetTransferResponse> transfers = new BudgetTransferRepository(jdbcTemplate).getTransfers();

        assertEquals("2026-10-24 10:00", transfers.get(0).dateTime());
        assertEquals("Daily", transfers.get(0).fromBudget());
        assertEquals("Household", transfers.get(0).toBudget());
        assertEquals(50_000L, transfers.get(0).amount());
        assertEquals("Reallocate", transfers.get(0).description());
    }

    @Test
    void findById_shouldMapTransferData() throws Exception {
        when(resultSet.getString("id")).thenReturn("tr1");
        when(resultSet.getString("from_budget_name")).thenReturn("Daily");
        when(resultSet.getString("to_budget_name")).thenReturn("Household");
        when(resultSet.getLong("amount")).thenReturn(50_000L);
        when(resultSet.getObject("date_time", LocalDateTime.class))
                .thenReturn(LocalDateTime.of(2026, 10, 24, 10, 0));

        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq("tr1")))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    RowMapper<BudgetTransferData> mapper = (RowMapper<BudgetTransferData>) invocation.getArgument(1);
                    return List.of(mapper.mapRow(resultSet, 0));
                });

        var transfer = new BudgetTransferRepository(jdbcTemplate).findById("tr1");

        assertTrue(transfer.isPresent());
        assertEquals("Daily", transfer.get().fromBudgetName());
        assertEquals("Household", transfer.get().toBudgetName());
        assertEquals(50_000L, transfer.get().amount());
        verify(resultSet).getObject("date_time", LocalDateTime.class);
    }
}
