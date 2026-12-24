package com.expensetracker.service;

import com.expensetracker.data.SavingsData;
import com.expensetracker.data.SavingsRepository;
import com.expensetracker.data.SavingsTransactionData;
import com.expensetracker.model.SavingsRequest;
import com.expensetracker.model.SavingsTransactionRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SavingsServiceTest {

    @Mock
    private SavingsRepository savingsRepository;
    @Mock
    private PeriodService periodService;

    private SavingsService service;

    @BeforeEach
    void setUp() {
        service = new SavingsService(savingsRepository, periodService);
    }

    @Test
    void createSavings_withInitialBalance_shouldRecordDeposit() {
        when(savingsRepository.create("Dana Darurat", 100_000, null)).thenReturn(1L);
        when(periodService.forDate(any())).thenReturn("2026-NOV-DEC");
        when(periodService.periodStart(any())).thenReturn(LocalDate.of(2026, 11, 25));

        service.createSavings(new SavingsRequest("Dana Darurat", 100_000L));

        verify(savingsRepository).insertTransaction(
                anyString(), eq(1L), any(LocalDateTime.class), eq("2026-NOV-DEC"),
                eq(LocalDate.of(2026, 11, 25)), eq("DEPOSIT"), eq(100_000L), eq("Saldo awal"));
    }

    @Test
    void createSavings_zeroBalance_shouldNotRecordTransaction() {
        when(savingsRepository.create("Liburan", 0, null)).thenReturn(2L);

        service.createSavings(new SavingsRequest("Liburan", null));

        verify(savingsRepository, never()).insertTransaction(
                anyString(), anyLong(), any(), anyString(), any(), anyString(), anyLong(), any());
    }

    @Test
    void createTransaction_withdrawExceedsBalance_shouldConflict() {
        when(savingsRepository.findActiveById(1L))
                .thenReturn(Optional.of(new SavingsData(1L, "Dana Darurat", 50_000, true)));
        when(savingsRepository.decreaseBalance(1L, 60_000)).thenReturn(false);

        assertThrows(ConflictException.class, () -> service.createTransaction(
                1L, new SavingsTransactionRequest("WITHDRAW", 60_000L, null, null)));

        verify(savingsRepository, never()).insertTransaction(
                anyString(), anyLong(), any(), anyString(), any(), anyString(), anyLong(), any());
    }

    @Test
    void createTransaction_deposit_shouldIncreaseBalanceAndRecordLedger() {
        when(savingsRepository.findActiveById(1L))
                .thenReturn(Optional.of(new SavingsData(1L, "Dana Darurat", 50_000, true)));
        when(periodService.forDate(any())).thenReturn("2026-NOV-DEC");
        when(periodService.periodStart(any())).thenReturn(LocalDate.of(2026, 11, 25));

        service.createTransaction(1L, new SavingsTransactionRequest("DEPOSIT", 25_000L,
                "2026-12-01 10:00", "Bonus"));

        verify(savingsRepository).increaseBalance(1L, 25_000);
        verify(savingsRepository).insertTransaction(
                anyString(), eq(1L), eq(LocalDateTime.of(2026, 12, 1, 10, 0)), eq("2026-NOV-DEC"),
                eq(LocalDate.of(2026, 11, 25)), eq("DEPOSIT"), eq(25_000L), eq("Bonus"));
    }

    @Test
    void deleteTransaction_otherPeriod_shouldConflict() {
        when(savingsRepository.findActiveById(1L))
                .thenReturn(Optional.of(new SavingsData(1L, "Dana Darurat", 50_000, true)));
        when(savingsRepository.findTransactionById("t1")).thenReturn(Optional.of(
                new SavingsTransactionData("t1", 1L, "Dana Darurat", "DEPOSIT", 50_000,
                        LocalDateTime.of(2026, 9, 1, 10, 0))));
        when(periodService.forDate(any())).thenReturn("2026-AUG-SEP");
        when(periodService.currentPeriod()).thenReturn("2026-NOV-DEC");

        assertThrows(ConflictException.class, () -> service.deleteTransaction(1L, "t1"));

        verify(savingsRepository, never()).softDeleteTransaction(anyString(), any());
        verify(savingsRepository, never()).decreaseBalance(anyLong(), anyLong());
    }

    @Test
    void deleteTransaction_deposit_shouldReverseBalance() {
        when(savingsRepository.findActiveById(1L))
                .thenReturn(Optional.of(new SavingsData(1L, "Dana Darurat", 50_000, true)));
        when(savingsRepository.findTransactionById("t1")).thenReturn(Optional.of(
                new SavingsTransactionData("t1", 1L, "Dana Darurat", "DEPOSIT", 20_000,
                        LocalDateTime.of(2026, 12, 1, 10, 0))));
        when(periodService.forDate(any())).thenReturn("2026-NOV-DEC");
        when(periodService.currentPeriod()).thenReturn("2026-NOV-DEC");
        when(savingsRepository.decreaseBalance(1L, 20_000)).thenReturn(true);

        service.deleteTransaction(1L, "t1");

        verify(savingsRepository).decreaseBalance(1L, 20_000);
        verify(savingsRepository).softDeleteTransaction(eq("t1"), any(LocalDateTime.class));
    }

    @Test
    void updateSavings_balanceChange_shouldRecordAdjustment() {
        when(savingsRepository.findActiveById(1L))
                .thenReturn(Optional.of(new SavingsData(1L, "Dana Darurat", 50_000, true)));
        when(savingsRepository.updateName(1L, "Dana Darurat")).thenReturn(true);
        when(periodService.forDate(any())).thenReturn("2026-NOV-DEC");
        when(periodService.periodStart(any())).thenReturn(LocalDate.of(2026, 11, 25));

        service.updateSavings(1L, new SavingsRequest("Dana Darurat", 60_000L));

        verify(savingsRepository).increaseBalance(1L, 10_000);
        verify(savingsRepository).insertTransaction(
                anyString(), eq(1L), any(LocalDateTime.class), eq("2026-NOV-DEC"),
                eq(LocalDate.of(2026, 11, 25)), eq("DEPOSIT"), eq(10_000L), eq("Penyesuaian saldo"));
        verify(savingsRepository).updateTarget(1L, null);
    }

    @Test
    void createSavings_withTarget_shouldStoreTarget() {
        when(savingsRepository.create("Dana Darurat", 0, 1_000_000L)).thenReturn(3L);

        service.createSavings(new SavingsRequest("Dana Darurat", null, 1_000_000L));

        verify(savingsRepository).create("Dana Darurat", 0, 1_000_000L);
    }

    @Test
    void createSavings_zeroTarget_shouldStoreNull() {
        when(savingsRepository.create("Liburan", 0, null)).thenReturn(4L);

        service.createSavings(new SavingsRequest("Liburan", null, 0L));

        verify(savingsRepository).create("Liburan", 0, null);
    }

    @Test
    void createSavings_negativeTarget_shouldValidationError() {
        assertThrows(ValidationException.class, () -> service.createSavings(
                new SavingsRequest("Liburan", null, -1L)));

        verify(savingsRepository, never()).create(anyString(), anyLong(), any());
    }

    @Test
    void updateSavings_targetChange_shouldUpdateTarget() {
        when(savingsRepository.findActiveById(1L))
                .thenReturn(Optional.of(new SavingsData(1L, "Dana Darurat", 50_000, true)));
        when(savingsRepository.updateName(1L, "Dana Darurat")).thenReturn(true);

        service.updateSavings(1L, new SavingsRequest("Dana Darurat", null, 500_000L));

        verify(savingsRepository).updateTarget(1L, 500_000L);
    }
}
