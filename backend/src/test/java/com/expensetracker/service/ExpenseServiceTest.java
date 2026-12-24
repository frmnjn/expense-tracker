package com.expensetracker.service;

import com.expensetracker.data.BudgetRepository;
import com.expensetracker.data.BudgetTransferData;
import com.expensetracker.data.BudgetTransferRepository;
import com.expensetracker.data.CategoryData;
import com.expensetracker.data.CategoryRepository;
import com.expensetracker.data.ExpenseData;
import com.expensetracker.data.ExpenseRepository;
import com.expensetracker.data.InvoiceData;
import com.expensetracker.data.PaydayOverrideRepository;
import com.expensetracker.data.TopUpData;
import com.expensetracker.data.TopUpRepository;
import com.expensetracker.data.VoiceNoteData;
import com.expensetracker.model.BatchExpenseItem;
import com.expensetracker.model.BatchExpenseRequest;
import com.expensetracker.model.BudgetCreateRequest;
import com.expensetracker.model.BudgetTransferRequest;
import com.expensetracker.model.BudgetUpdateRequest;
import com.expensetracker.model.CategoryCreateRequest;
import com.expensetracker.model.CategoryUpdateRequest;
import com.expensetracker.model.ExpenseRequest;
import com.expensetracker.model.TopUpRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    @Mock
    private BudgetRepository budgetRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private ExpenseRepository expenseRepository;
    @Mock
    private TopUpRepository topUpRepository;
    @Mock
    private BudgetTransferRepository budgetTransferRepository;
    @Mock
    private InvoiceService invoiceService;
    @Mock
    private VoiceNoteService voiceNoteService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private PaydayOverrideRepository paydayOverrideRepository;

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-10-24T03:00:00Z"), ZoneId.of("Asia/Jakarta"));

    private ExpenseService expenseService;

    @BeforeEach
    void setUp() {
        expenseService = new ExpenseService(budgetRepository, categoryRepository, expenseRepository, topUpRepository,
                budgetTransferRepository, invoiceService, voiceNoteService, notificationService,
                new PeriodService(paydayOverrideRepository, FIXED_CLOCK));
    }

    private static ExpenseRequest validRequest() {
        return new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", 35000L, null, null);
    }

    private static ExpenseData expenseData() {
        return new ExpenseData("id123", "2026-JUL-AUG", "2026-08-06 14:30", "Makan Siang", "Daily",
                35000L, null, false, false, null, null, null);
    }

    private static ExpenseData expenseDataWithVoiceNote() {
        return new ExpenseData("id123", "2026-JUL-AUG", "2026-08-06 14:30", "Makan Siang", "Daily",
                35000L, null, false, false, null, null, null, null, "vn-1");
    }

    @Test
    void getExpense_existingId_shouldReturnResponse() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());

        var response = expenseService.getExpense("id123");

        assertEquals("id123", response.id());
        assertEquals("Makan Siang", response.name());
        assertEquals(35000L, response.amount());
    }

    @Test
    void getExpense_unknownId_shouldThrow() {
        when(expenseRepository.findById("nope")).thenReturn(null);

        assertThrows(NotFoundException.class, () -> expenseService.getExpense("nope"));
    }

    @Test
    void createExpense_validRequest_shouldInsertAndDecrementBudget() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        assertDoesNotThrow(() -> expenseService.createExpense(validRequest()));
        verify(expenseRepository).insert(anyString(), eq("2026-JUL-AUG"), eq(LocalDate.of(2026, 7, 24)),
                eq(LocalDateTime.of(2026, 8, 6, 14, 30)), eq(1L), eq(null), eq("Makan Siang"), eq(35000L), eq(null));
        verify(budgetRepository).adjustBalance("Daily", -35000L);
    }

    @Test
    void createExpense_dateTimeOnCutoff_shouldUseNextPeriod() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        ExpenseRequest request = new ExpenseRequest("2026-08-25 08:00", "Makan Siang", "Daily", 35000L, null, null);
        assertDoesNotThrow(() -> expenseService.createExpense(request));
        verify(expenseRepository).insert(anyString(), eq("2026-AUG-SEP"), eq(LocalDate.of(2026, 8, 25)),
                eq(LocalDateTime.of(2026, 8, 25, 8, 0)), anyLong(), any(), anyString(), anyLong(), any());
    }

    @Test
    void createExpense_missingDateTime_shouldReject() {
        ExpenseRequest request = new ExpenseRequest(null, "Makan Siang", "Daily", 35000L, null, null);
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("DateTime is required", ex.getMessage());
        verify(expenseRepository, never()).insert(any(), any(), any(), any(), anyLong(), any(), any(), anyLong(), any());
        verify(budgetRepository, never()).adjustBalance(any(), anyLong());
    }

    @Test
    void createExpense_invalidDateTimeFormat_shouldReject() {
        ExpenseRequest request = new ExpenseRequest("06-08-2026", "Makan Siang", "Daily", 35000L, null, null);
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("DateTime must be in yyyy-MM-dd HH:mm format", ex.getMessage());
    }

    @Test
    void createExpense_missingName_shouldReject() {
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", null, "Daily", 35000L, null, null);
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("Name is required", ex.getMessage());
    }

    @Test
    void createExpense_nameTooLong_shouldReject() {
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "x".repeat(256), "Daily", 35000L, null, null);
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("Name must be at most 255 characters", ex.getMessage());
    }

    @Test
    void createExpense_missingBudget_shouldReject() {
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", null, 35000L, null, null);
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("Budget is required", ex.getMessage());
    }

    @Test
    void createExpense_missingAmount_shouldReject() {
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", null, null, null);
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("Amount is required", ex.getMessage());
    }

    @Test
    void createExpense_zeroAmount_shouldReject() {
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", 0L, null, null);
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("Amount must be greater than 0", ex.getMessage());
    }

    @Test
    void createExpense_descriptionTooLong_shouldReject() {
        ExpenseRequest request = new ExpenseRequest(
                "2026-08-06 14:30", "Makan Siang", "Daily", 35000L, "x".repeat(10001), null);
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("Description must be at most 10000 characters", ex.getMessage());
    }

    @Test
    void expenseRequest_deserializesVoiceNoteId() throws Exception {
        ExpenseRequest request = new tools.jackson.databind.ObjectMapper().readValue(
                "{\"dateTime\":\"2026-08-06 14:30\",\"name\":\"Belanja sayur\",\"budget\":\"Daily\","
                        + "\"amount\":35000,\"voiceNoteId\":\"vn-1\"}",
                ExpenseRequest.class);

        assertEquals("vn-1", request.voiceNoteId());
        assertEquals(35000L, request.amount());
    }

    @Test
    void createExpense_withVoiceNoteInReview_shouldAttachAndMarkSubmitted() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(voiceNoteService.requireVoiceNote("vn-1"))
                .thenReturn(new VoiceNoteData("vn-1", "2026-JUL-AUG", "2026-08-06 14:30", "vn-1.webm",
                        "audio/webm", 4000, "2026-08-06T14:31:00", "TO_REVIEW", 0, 0, "GEMINI"));
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Belanja sayur", "Daily", null,
                35000L, null, null, "vn-1");

        assertDoesNotThrow(() -> expenseService.createExpense(request));

        verify(expenseRepository).attachVoiceNote(anyString(), eq("vn-1"));
        verify(voiceNoteService).markSubmitted("vn-1", LocalDate.of(2026, 8, 6));
    }

    @Test
    void createExpense_withSubmittedVoiceNote_shouldRejectWithoutInsert() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(voiceNoteService.requireVoiceNote("vn-1"))
                .thenReturn(new VoiceNoteData("vn-1", "2026-JUL-AUG", "2026-08-06 14:30", "vn-1.webm",
                        "audio/webm", 4000, "2026-08-06T14:31:00", "SUBMITTED", 0, 0, "GEMINI"));
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Belanja sayur", "Daily", null,
                35000L, null, null, "vn-1");

        ConflictException ex = assertThrows(ConflictException.class, () -> expenseService.createExpense(request));
        assertEquals("Voice note is not ready for review or already submitted", ex.getMessage());
        verify(expenseRepository, never()).insert(anyString(), anyString(), any(), any(), anyLong(), any(),
                anyString(), anyLong(), any());
    }

    @Test
    void updateExpense_changeAmount_sameBudget_shouldAdjustBalanceByDelta() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", 20000L, null, null);
        assertDoesNotThrow(() -> expenseService.updateExpense("id123", request));
        verify(budgetRepository).adjustBalance("Daily", 15000L);
        verify(expenseRepository).update(eq("id123"), eq("2026-JUL-AUG"), eq(LocalDate.of(2026, 7, 24)),
                eq(LocalDateTime.of(2026, 8, 6, 14, 30)), eq(1L), eq(null), eq("Makan Siang"), eq(20000L), eq(null));
    }

    @Test
    void updateExpense_changeBudget_shouldMoveBalanceBetweenBudgets() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());
        when(budgetRepository.findIdByName("Weekly")).thenReturn(2L);
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Weekly", 35000L, null, null);
        assertDoesNotThrow(() -> expenseService.updateExpense("id123", request));
        verify(budgetRepository).adjustBalance("Daily", 35000L);
        verify(budgetRepository).adjustBalance("Weekly", -35000L);
    }

    @Test
    void updateExpense_notFound_shouldReject() {
        when(expenseRepository.findById("missing")).thenReturn(null);
        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> expenseService.updateExpense("missing", validRequest()));
        assertEquals("Expense not found", ex.getMessage());
    }

    @Test
    void deleteExpense_shouldReturnAmountToBudgetAndSoftDelete() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());
        assertDoesNotThrow(() -> expenseService.deleteExpense("id123"));
        verify(budgetRepository).adjustBalance("Daily", 35000L);
        verify(expenseRepository).softDelete("id123");
        verify(voiceNoteService, never()).deleteIfUnused(anyString());
    }

    @Test
    void deleteExpense_alreadyDeleted_shouldRejectWithoutRefund() {
        when(expenseRepository.findById("id123")).thenReturn(null);

        assertThrows(NotFoundException.class, () -> expenseService.deleteExpense("id123"));
        verify(budgetRepository, never()).adjustBalance(anyString(), anyLong());
        verify(expenseRepository, never()).softDelete("id123");
    }

    @Test
    void deleteExpense_withVoiceNote_shouldDeleteVoiceNoteIfUnused() {
        when(expenseRepository.findById("id123")).thenReturn(expenseDataWithVoiceNote());
        assertDoesNotThrow(() -> expenseService.deleteExpense("id123"));
        verify(expenseRepository).softDelete("id123");
        verify(voiceNoteService).deleteIfUnused("vn-1");
    }

    @Test
    void getExpenses_missingPeriod_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.getExpenses(""));
        assertEquals("Period is required", ex.getMessage());
    }

    @Test
    void getSummary_shouldAggregateTotalAndByBudget() {
        when(expenseRepository.getExpenses("2026-JUL-AUG")).thenReturn(List.of(
                new ExpenseData("1", "2026-JUL-AUG", "2026-08-01 09:00", "a", "Daily", 1000L, null, false, false, null, null, null),
                new ExpenseData("2", "2026-JUL-AUG", "2026-08-02 09:00", "b", "Daily", 2000L, null, false, false, null, null, null),
                new ExpenseData("3", "2026-JUL-AUG", "2026-08-03 09:00", "c", "Weekly", 5000L, null, false, false, null, null, null)));
        var summary = expenseService.getSummary("2026-JUL-AUG");
        assertEquals(8000L, summary.total());
        assertEquals(3, summary.count());
        assertEquals("Weekly", summary.byBudget().get(0).budget());
        assertEquals(5000L, summary.byBudget().get(0).amount());
        assertEquals(1, summary.byBudget().get(0).count());
        assertEquals("Daily", summary.byBudget().get(1).budget());
        assertEquals(3000L, summary.byBudget().get(1).amount());
        assertEquals(2, summary.byBudget().get(1).count());
    }

    @Test
    void getSummary_missingPeriod_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.getSummary(""));
        assertEquals("Period is required", ex.getMessage());
    }

    @Test
    void createTopUp_validRequest_shouldInsertAndIncreaseBalance() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        assertDoesNotThrow(() -> expenseService.createTopUp(
                new TopUpRequest("2026-08-07 10:00", "Daily", 50000L, "Gaji")));
        verify(topUpRepository).insert(anyString(), eq(LocalDateTime.of(2026, 8, 7, 10, 0)),
                eq(1L), eq(50000L), eq("Gaji"));
        verify(budgetRepository).adjustBalance("Daily", 50000L);
    }

    @Test
    void createTopUp_missingBudget_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createTopUp(new TopUpRequest(null, "", 50000L, null)));
        assertEquals("Budget is required", ex.getMessage());
    }

    @Test
    void createTopUp_zeroAmount_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createTopUp(new TopUpRequest(null, "Daily", 0L, null)));
        assertEquals("Amount must be greater than 0", ex.getMessage());
    }

    @Test
    void deleteTopUp_currentPeriod_shouldDecreaseBalanceAndDelete() {
        when(topUpRepository.findById("t1"))
                .thenReturn(Optional.of(new TopUpData("t1", "Daily", 50000L,
                        LocalDateTime.of(2026, 10, 24, 10, 0))));

        assertDoesNotThrow(() -> expenseService.deleteTopUp("t1"));

        verify(budgetRepository).adjustBalance("Daily", -50000L);
        verify(topUpRepository).softDeleteById(eq("t1"), any(LocalDateTime.class));
    }

    @Test
    void deleteTopUp_pastPeriod_shouldReject() {
        when(topUpRepository.findById("t1"))
                .thenReturn(Optional.of(new TopUpData("t1", "Daily", 50000L,
                        LocalDateTime.of(2026, 8, 7, 10, 0))));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> expenseService.deleteTopUp("t1"));
        assertEquals("Top-up can only be deleted in the current period", ex.getMessage());
        verify(topUpRepository, never()).softDeleteById(anyString(), any(LocalDateTime.class));
        verify(budgetRepository, never()).adjustBalance(anyString(), anyLong());
    }

    @Test
    void deleteTopUp_missing_shouldThrowNotFound() {
        when(topUpRepository.findById("missing")).thenReturn(Optional.empty());

        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> expenseService.deleteTopUp("missing"));
        assertEquals("Top-up not found", ex.getMessage());
        verify(topUpRepository, never()).softDeleteById(anyString(), any(LocalDateTime.class));
    }

    @Test
    void createTransfer_validRequest_shouldInsertAndMoveBalance() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(budgetRepository.findIdByName("Household")).thenReturn(2L);

        assertDoesNotThrow(() -> expenseService.createTransfer(
                new BudgetTransferRequest("2026-10-24 10:00", "Daily", "Household", 50000L, "Reallocate")));

        verify(budgetTransferRepository).insert(anyString(), eq(LocalDateTime.of(2026, 10, 24, 10, 0)),
                eq(1L), eq(2L), eq(50000L), eq("Reallocate"));
        verify(budgetRepository).adjustBalance("Daily", -50000L);
        verify(budgetRepository).adjustBalance("Household", 50000L);
    }

    @Test
    void createTransfer_sameBudget_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createTransfer(
                        new BudgetTransferRequest(null, "Daily", "Daily", 50000L, null)));
        assertEquals("From and to budget must be different", ex.getMessage());
        verify(budgetTransferRepository, never()).insert(anyString(), any(), anyLong(), anyLong(), anyLong(), any());
        verify(budgetRepository, never()).adjustBalance(anyString(), anyLong());
    }

    @Test
    void createTransfer_zeroAmount_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createTransfer(
                        new BudgetTransferRequest(null, "Daily", "Household", 0L, null)));
        assertEquals("Amount must be greater than 0", ex.getMessage());
    }

    @Test
    void createTransfer_missingBudget_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createTransfer(
                        new BudgetTransferRequest(null, "", "Household", 50000L, null)));
        assertEquals("From budget is required", ex.getMessage());
    }

    @Test
    void deleteTransfer_currentPeriod_shouldRestoreBalancesAndDelete() {
        when(budgetTransferRepository.findById("tr1"))
                .thenReturn(Optional.of(new BudgetTransferData("tr1", "Daily", "Household", 50000L,
                        LocalDateTime.of(2026, 10, 24, 10, 0))));

        assertDoesNotThrow(() -> expenseService.deleteTransfer("tr1"));

        verify(budgetRepository).adjustBalance("Daily", 50000L);
        verify(budgetRepository).adjustBalance("Household", -50000L);
        verify(budgetTransferRepository).softDeleteById(eq("tr1"), any(LocalDateTime.class));
    }

    @Test
    void deleteTransfer_pastPeriod_shouldReject() {
        when(budgetTransferRepository.findById("tr1"))
                .thenReturn(Optional.of(new BudgetTransferData("tr1", "Daily", "Household", 50000L,
                        LocalDateTime.of(2026, 8, 7, 10, 0))));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> expenseService.deleteTransfer("tr1"));
        assertEquals("Transfer can only be deleted in the current period", ex.getMessage());
        verify(budgetTransferRepository, never()).softDeleteById(anyString(), any(LocalDateTime.class));
        verify(budgetRepository, never()).adjustBalance(anyString(), anyLong());
    }

    @Test
    void getTrend_shouldReturnLastThreePeriodsIncludingEmptyOnes() {
        when(expenseRepository.totalForPeriod("2026-AUG-SEP")).thenReturn(3000L);
        when(expenseRepository.countForPeriod("2026-AUG-SEP")).thenReturn(2);
        when(expenseRepository.totalForPeriod("2026-SEP-OCT")).thenReturn(0L);
        when(expenseRepository.countForPeriod("2026-SEP-OCT")).thenReturn(0);
        when(expenseRepository.totalForPeriod("2026-OCT-NOV")).thenReturn(5000L);
        when(expenseRepository.countForPeriod("2026-OCT-NOV")).thenReturn(1);

        var trend = expenseService.getTrend(3);

        assertEquals(3, trend.periods().size());
        assertEquals("2026-AUG-SEP", trend.periods().get(0).period());
        assertEquals(3000L, trend.periods().get(0).total());
        assertEquals("2026-SEP-OCT", trend.periods().get(1).period());
        assertEquals(0L, trend.periods().get(1).total());
        assertEquals(0, trend.periods().get(1).count());
        assertEquals("2026-OCT-NOV", trend.periods().get(2).period());
        assertEquals(5000L, trend.periods().get(2).total());
    }

    @Test
    void getTrend_invalidMonths_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.getTrend(0));
        assertEquals("Months must be greater than 0", ex.getMessage());
    }

    @Test
    void createBudget_validRequest_shouldCreateWithDefaultBalance() {
        assertDoesNotThrow(() -> expenseService.createBudget(new BudgetCreateRequest("Gadget", null, null, null)));
        verify(budgetRepository).create("Gadget", 0L, 0L, null);
    }

    @Test
    void createBudget_withBalance_shouldCreateWithBalance() {
        assertDoesNotThrow(() -> expenseService.createBudget(new BudgetCreateRequest("Gadget", 100000L, null, null)));
        verify(budgetRepository).create("Gadget", 100000L, 0L, null);
    }

    @Test
    void createBudget_withAlertThreshold_shouldCreateWithThreshold() {
        assertDoesNotThrow(() -> expenseService.createBudget(new BudgetCreateRequest("Gadget", 100000L, 50000L, null)));
        verify(budgetRepository).create("Gadget", 100000L, 50000L, null);
    }

    @Test
    void createBudget_negativeThreshold_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createBudget(new BudgetCreateRequest("Gadget", null, -1L, null)));
        assertEquals("Alert threshold must be greater than or equal to 0", ex.getMessage());
    }

    @Test
    void createBudget_missingName_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createBudget(new BudgetCreateRequest("", null, null, null)));
        assertEquals("Name is required", ex.getMessage());
    }

    @Test
    void createBudget_duplicate_shouldReject() {
        doThrow(new IllegalStateException("dup")).when(budgetRepository).create("Gadget", 0L, 0L, null);
        ConflictException ex = assertThrows(ConflictException.class,
                () -> expenseService.createBudget(new BudgetCreateRequest("Gadget", null, null, null)));
        assertEquals("Budget already exists", ex.getMessage());
    }

    @Test
    void deleteBudget_found_shouldSoftDelete() {
        when(budgetRepository.softDelete("Gadget")).thenReturn(true);
        assertDoesNotThrow(() -> expenseService.deleteBudget("Gadget"));
        verify(budgetRepository).softDelete("Gadget");
    }

    @Test
    void deleteBudget_notFound_shouldReject() {
        when(budgetRepository.softDelete("Gadget")).thenReturn(false);
        NotFoundException ex = assertThrows(NotFoundException.class, () -> expenseService.deleteBudget("Gadget"));
        assertEquals("Budget not found", ex.getMessage());
    }

    @Test
    void updateBudget_shouldRenameAndSetBalance() {
        when(budgetRepository.update("Gadget", "Gadget2", 200000L, null, null)).thenReturn(true);
        assertDoesNotThrow(() -> expenseService.updateBudget("Gadget", new BudgetUpdateRequest("Gadget2", 200000L, null, null)));
        verify(budgetRepository).update("Gadget", "Gadget2", 200000L, null, null);
    }

    @Test
    void updateBudget_withAlertThreshold_shouldUpdateThreshold() {
        when(budgetRepository.update("Gadget", "Gadget", 200000L, 50000L, null)).thenReturn(true);
        assertDoesNotThrow(() -> expenseService.updateBudget("Gadget", new BudgetUpdateRequest("Gadget", 200000L, 50000L, null)));
        verify(budgetRepository).update("Gadget", "Gadget", 200000L, 50000L, null);
    }

    @Test
    void updateBudget_negativeThreshold_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.updateBudget("Gadget", new BudgetUpdateRequest("Gadget", 200000L, -1L, null)));
        assertEquals("Alert threshold must be greater than or equal to 0", ex.getMessage());
    }

    @Test
    void updateBudget_notFound_shouldReject() {
        when(budgetRepository.update("Gadget", "Gadget2", null, null, null)).thenReturn(false);
        NotFoundException ex = assertThrows(NotFoundException.class,
                () -> expenseService.updateBudget("Gadget", new BudgetUpdateRequest("Gadget2", null, null, null)));
        assertEquals("Budget not found", ex.getMessage());
    }

    @Test
    void updateBudget_duplicateName_shouldReject() {
        when(budgetRepository.update("Gadget", "Household", null, null, null)).thenThrow(new IllegalStateException("dup"));
        ConflictException ex = assertThrows(ConflictException.class,
                () -> expenseService.updateBudget("Gadget", new BudgetUpdateRequest("Household", null, null, null)));
        assertEquals("Budget already exists", ex.getMessage());
    }

    @Test
    void updateBudget_missingName_shouldReject() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.updateBudget("Gadget", new BudgetUpdateRequest("", null, null, null)));
        assertEquals("Name is required", ex.getMessage());
    }

    @Test
    void createExpense_withInvoiceInSamePeriod_shouldAttachInvoice() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(invoiceService.requireInvoice("inv-1")).thenReturn(new InvoiceData("inv-1", "2026-JUL-AUG", "f.jpg", "2026-07-25T09:00:00", "SUBMITTED", null));
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", 35000L, null, "inv-1");
        assertDoesNotThrow(() -> expenseService.createExpense(request));
        verify(expenseRepository).attachInvoice(anyString(), eq("inv-1"));
        verify(invoiceService).markSubmitted("inv-1");
    }

    @Test
    void createExpense_withInvoiceFromOtherPeriod_shouldReject() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(invoiceService.requireInvoice("inv-9")).thenReturn(new InvoiceData("inv-9", "2026-AUG-SEP", "f.jpg", "2026-08-25T09:00:00", "SUBMITTED", null));
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", 35000L, null, "inv-9");
        ValidationException ex = assertThrows(ValidationException.class, () -> expenseService.createExpense(request));
        assertEquals("Invoice is not in the same period as the expense", ex.getMessage());
        verify(expenseRepository, never()).attachInvoice(any(), any());
    }

    @Test
    void createExpense_withMissingInvoice_shouldReject() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(invoiceService.requireInvoice("missing")).thenThrow(new NotFoundException("Invoice not found"));
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", 35000L, null, "missing");
        NotFoundException ex = assertThrows(NotFoundException.class, () -> expenseService.createExpense(request));
        assertEquals("Invoice not found", ex.getMessage());
    }

    @Test
    void attachPhoto_shouldCreateInvoiceAndAttach() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());
        when(invoiceService.createInvoice(eq("2026-JUL-AUG"), eq(LocalDate.of(2026, 7, 24)), any()))
                .thenReturn("inv-new");
        MultipartFile file = mock(MultipartFile.class);
        assertDoesNotThrow(() -> expenseService.attachPhoto("id123", file));
        verify(invoiceService).createInvoice(eq("2026-JUL-AUG"), eq(LocalDate.of(2026, 7, 24)), eq(file));
        verify(expenseRepository).attachInvoice("id123", "inv-new");
    }

    @Test
    void getPhotoPath_withInvoice_shouldResolveViaInvoice() {
        when(expenseRepository.findById("id123")).thenReturn(
                new ExpenseData("id123", "2026-JUL-AUG", "2026-08-06 14:30", "Makan Siang", "Daily",
                        35000L, null, false, true, "inv-1", null, null));
        when(invoiceService.getInvoicePhotoPath("inv-1")).thenReturn("/uploads/inv-1.jpg");
        assertEquals("/uploads/inv-1.jpg", expenseService.getPhotoPath("id123"));
    }

    @Test
    void getPhotoPath_withoutInvoice_shouldReturnNull() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());
        assertEquals(null, expenseService.getPhotoPath("id123"));
        verify(invoiceService, never()).getInvoicePhotoPath(anyString());
    }

    @Test
    void detachPhoto_shouldClearInvoice() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());
        assertDoesNotThrow(() -> expenseService.detachPhoto("id123"));
        verify(expenseRepository).detachPhoto("id123");
        verify(invoiceService, never()).deleteIfUnused(anyString());
    }

    @Test
    void detachPhoto_withInvoice_shouldCleanupIfUnused() {
        when(expenseRepository.findById("id123")).thenReturn(
                new ExpenseData("id123", "2026-JUL-AUG", "2026-08-06 14:30", "Makan Siang", "Daily",
                        35000L, null, false, true, "inv-1", null, null));
        when(invoiceService.deleteIfUnused("inv-1")).thenReturn(true);
        assertDoesNotThrow(() -> expenseService.detachPhoto("id123"));
        verify(expenseRepository).detachPhoto("id123");
        verify(invoiceService).deleteIfUnused("inv-1");
    }

    @Test
    void detachPhoto_notFound_shouldReject() {
        when(expenseRepository.findById("missing")).thenReturn(null);
        NotFoundException ex = assertThrows(NotFoundException.class, () -> expenseService.detachPhoto("missing"));
        assertEquals("Expense not found", ex.getMessage());
        verify(expenseRepository, never()).detachPhoto(anyString());
    }

    @Test
    void updateExpense_withInvoiceInSamePeriod_shouldAttachInvoice() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(invoiceService.requireInvoice("inv-1")).thenReturn(new InvoiceData("inv-1", "2026-JUL-AUG", "f.jpg", "2026-07-25T09:00:00", "SUBMITTED", null));
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", 35000L, null, "inv-1");
        assertDoesNotThrow(() -> expenseService.updateExpense("id123", request));
        verify(expenseRepository).attachInvoice("id123", "inv-1");
    }

    @Test
    void updateExpense_withInvoiceFromOtherPeriod_shouldReject() {
        when(expenseRepository.findById("id123")).thenReturn(expenseData());
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(invoiceService.requireInvoice("inv-9")).thenReturn(new InvoiceData("inv-9", "2026-AUG-SEP", "f.jpg", "2026-08-25T09:00:00", "SUBMITTED", null));
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Makan Siang", "Daily", 35000L, null, "inv-9");
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.updateExpense("id123", request));
        assertEquals("Invoice is not in the same period as the expense", ex.getMessage());
        verify(expenseRepository, never()).attachInvoice(any(), any());
    }

    @Test
    void createExpense_budgetBelowThreshold_shouldSendAlert() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(budgetRepository.getAlertThreshold("Daily")).thenReturn(50000L);
        when(budgetRepository.getBalance("Daily")).thenReturn(30000L);
        assertDoesNotThrow(() -> expenseService.createExpense(validRequest()));
        verify(notificationService).sendExpenseCreated(eq("Makan Siang"), eq("Daily"), eq(35000L), anyString(),
                eq(30000L));
        verify(notificationService).sendBudgetAlert(eq("Daily"), eq(30000L), eq(50000L));
    }

    @Test
    void createExpense_thresholdZero_shouldNotSendAlert() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(budgetRepository.getAlertThreshold("Daily")).thenReturn(0L);
        when(budgetRepository.getBalance("Daily")).thenReturn(10000L);
        assertDoesNotThrow(() -> expenseService.createExpense(validRequest()));
        verify(notificationService).sendExpenseCreated(eq("Makan Siang"), eq("Daily"), eq(35000L), anyString(),
                eq(10000L));
        verify(notificationService, never()).sendBudgetAlert(anyString(), anyLong(), anyLong());
    }

    @Test
    void createExpenseBatch_shouldInsertEachAdjustBalanceAggregatedAndMarkSubmitted() {
        when(budgetRepository.findIdByName("Alana")).thenReturn(1L);
        when(budgetRepository.findIdByName("Household")).thenReturn(2L);
        BatchExpenseRequest request = new BatchExpenseRequest("2026-08-06 14:30", "inv-1", List.of(
                new BatchExpenseItem("Popok", "Alana", 50000L, "Popok MamyPoko"),
                new BatchExpenseItem("Kopi", "Household", 15000L, null)));
        int count = expenseService.createExpenseBatch(request);
        assertEquals(2, count);
        verify(expenseRepository, times(2)).insert(anyString(), eq("2026-JUL-AUG"),
                eq(LocalDate.of(2026, 7, 24)), eq(LocalDateTime.of(2026, 8, 6, 14, 30)), anyLong(), any(), anyString(),
                anyLong(), any());
        verify(expenseRepository, times(2)).attachInvoice(anyString(), eq("inv-1"));
        verify(budgetRepository).adjustBalance("Alana", -50000L);
        verify(budgetRepository).adjustBalance("Household", -15000L);
        verify(invoiceService).markSubmitted("inv-1");
    }

    @Test
    void createExpenseBatch_invoiceOtherPeriod_shouldUpdateInvoicePeriod() {
        when(budgetRepository.findIdByName("Household")).thenReturn(2L);
        BatchExpenseRequest request = new BatchExpenseRequest("2026-08-06 14:30", "inv-9", List.of(
                new BatchExpenseItem("Kopi", "Household", 15000L, null)));
        assertDoesNotThrow(() -> expenseService.createExpenseBatch(request));
        verify(invoiceService).updatePeriod("inv-9", LocalDate.of(2026, 8, 6));
        verify(expenseRepository).insert(anyString(), eq("2026-JUL-AUG"),
                eq(LocalDate.of(2026, 7, 24)), eq(LocalDateTime.of(2026, 8, 6, 14, 30)), eq(2L), eq(null), eq("Kopi"),
                eq(15000L), eq(null));
    }

    @Test
    void createExpenseBatch_withVoiceNote_shouldAttachAndMarkSubmitted() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(voiceNoteService.requireVoiceNote("vn-1"))
                .thenReturn(new VoiceNoteData("vn-1", "2026-JUL-AUG", "2026-08-06 14:30", "vn-1.webm",
                        "audio/webm", 4000, "2026-08-06T14:31:00", "TO_REVIEW", 0, 0, "GEMINI"));
        BatchExpenseRequest request = new BatchExpenseRequest("2026-08-06 14:30", null, "vn-1", List.of(
                new BatchExpenseItem("Sayur", "Daily", 20000L, null),
                new BatchExpenseItem("Telur", "Daily", 30000L, null)));

        int count = expenseService.createExpenseBatch(request);

        assertEquals(2, count);
        verify(expenseRepository, times(2)).attachVoiceNote(anyString(), eq("vn-1"));
        verify(voiceNoteService).markSubmitted("vn-1", LocalDate.of(2026, 8, 6));
        verify(budgetRepository).adjustBalance("Daily", -50000L);
    }

    @Test
    void createExpenseBatch_missingGroup_shouldReject() {
        BatchExpenseRequest request = new BatchExpenseRequest("2026-08-06 14:30", null, List.of());
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createExpenseBatch(request));
        assertEquals("At least one expense is required", ex.getMessage());
    }

    @Test
    void createExpenseBatch_zeroAmount_shouldReject() {
        BatchExpenseRequest request = new BatchExpenseRequest("2026-08-06 14:30", null, List.of(
                new BatchExpenseItem("Kopi", "Household", 0L, null)));
        ValidationException ex = assertThrows(ValidationException.class,
                () -> expenseService.createExpenseBatch(request));
        assertEquals("Amount must be greater than 0", ex.getMessage());
        verify(expenseRepository, never()).insert(any(), any(), any(), any(), anyLong(), any(), any(), anyLong(), any());
    }

    @Test
    void createTopUp_shouldSendTopUpNotification() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(budgetRepository.getBalance("Daily")).thenReturn(150000L);
        assertDoesNotThrow(() -> expenseService.createTopUp(
                new TopUpRequest("2026-08-07 10:00", "Daily", 50000L, "Gaji")));
        verify(notificationService).sendTopUp("Daily", 50000L, 150000L);
    }

    @Test
    void createExpense_withCategory_shouldResolveCategoryId() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(categoryRepository.findIdByBudgetAndName(1L, "Coffee")).thenReturn(9L);
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Kopi", "Daily", "Coffee", 35000L, null, null);
        assertDoesNotThrow(() -> expenseService.createExpense(request));
        verify(expenseRepository).insert(anyString(), eq("2026-JUL-AUG"), eq(LocalDate.of(2026, 7, 24)),
                eq(LocalDateTime.of(2026, 8, 6, 14, 30)), eq(1L), eq(9L), eq("Kopi"), eq(35000L), eq(null));
    }

    @Test
    void createExpense_categoryNotInBudget_shouldReject() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        when(categoryRepository.findIdByBudgetAndName(1L, "Nope")).thenReturn(null);
        ExpenseRequest request = new ExpenseRequest("2026-08-06 14:30", "Kopi", "Daily", "Nope", 35000L, null, null);
        NotFoundException ex = assertThrows(NotFoundException.class, () -> expenseService.createExpense(request));
        assertTrue(ex.getMessage().contains("Category not found"));
    }

    @Test
    void getSummary_shouldBreakdownByCategoryIncludingUncategorized() {
        when(expenseRepository.getExpenses("2026-JUL-AUG")).thenReturn(List.of(
                new ExpenseData("1", "2026-JUL-AUG", "2026-08-01 09:00", "a", "Daily", 1000L, null, false, false, null,
                        null, null, "Coffee"),
                new ExpenseData("2", "2026-JUL-AUG", "2026-08-02 09:00", "b", "Daily", 2000L, null, false, false, null,
                        null, null, null)));
        var summary = expenseService.getSummary("2026-JUL-AUG");
        var daily = summary.byBudget().stream().filter(b -> b.budget().equals("Daily")).findFirst().orElseThrow();
        assertEquals(2, daily.categories().size());
        var coffee = daily.categories().stream()
                .filter(c -> c.category().equals("Coffee")).findFirst().orElseThrow();
        assertEquals(1000L, coffee.amount());
        var uncategorized = daily.categories().stream()
                .filter(c -> c.category().equals("Uncategorized")).findFirst().orElseThrow();
        assertEquals(2000L, uncategorized.amount());
    }

    @Test
    void createCategory_duplicate_shouldReject() {
        when(budgetRepository.findIdByName("Daily")).thenReturn(1L);
        doThrow(new IllegalStateException("dup")).when(categoryRepository).create(1L, "Coffee", null);
        assertThrows(ConflictException.class,
                () -> expenseService.createCategory(new CategoryCreateRequest("Daily", "Coffee", null)));
    }

    @Test
    void deleteCategory_notFound_shouldReject() {
        when(categoryRepository.findById(5L)).thenReturn(null);
        assertThrows(NotFoundException.class, () -> expenseService.deleteCategory(5L));
    }
}
