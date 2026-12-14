package com.expensetracker.service;

import com.expensetracker.data.ExpenseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillReminderServiceTest {

    @Mock
    private ExpenseRepository expenseRepository;
    @Mock
    private NotificationService notificationService;

    private BillReminderService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T01:00:00Z"), ZoneId.of("UTC"));
        service = createService(true, "Listrik,WIFI,IPL", clock);
    }

    private BillReminderService createService(boolean enabled, String budgets, Clock clock) {
        return new BillReminderService(expenseRepository, notificationService, clock,
                enabled, budgets, "Asia/Jakarta");
    }

    @Test
    void beforeDayThree_shouldNotCheckOrSend() {
        service.remindIfDue(LocalDate.of(2026, 12, 2));

        verifyNoInteractions(expenseRepository, notificationService);
    }

    @Test
    void dayThree_withNoExpenses_shouldSendCombinedReminder() {
        when(expenseRepository.findBudgetNamesWithExpenses(
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2027, 1, 1, 0, 0)))
                .thenReturn(List.of());

        service.remindIfDue(LocalDate.of(2026, 12, 3));

        verify(notificationService).sendBillReminder(List.of("Listrik", "WIFI", "IPL"), "December 2026");
    }

    @Test
    void dayThree_withPartialPayments_shouldListOnlyMissingBudgets() {
        when(expenseRepository.findBudgetNamesWithExpenses(
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2027, 1, 1, 0, 0)))
                .thenReturn(List.of("Listrik", "IPL"));

        service.remindIfDue(LocalDate.of(2026, 12, 3));

        verify(notificationService).sendBillReminder(List.of("WIFI"), "December 2026");
    }

    @Test
    void allBudgetsRecorded_shouldNotSendReminder() {
        when(expenseRepository.findBudgetNamesWithExpenses(
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2027, 1, 1, 0, 0)))
                .thenReturn(List.of("listrik", "wifi", "ipl"));

        service.remindIfDue(LocalDate.of(2026, 12, 3));

        verifyNoInteractions(notificationService);
    }

    @Test
    void reminderShouldStopTheNextDayAfterAllBillsRecorded() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2027, 1, 1, 0, 0);
        when(expenseRepository.findBudgetNamesWithExpenses(start, end))
                .thenReturn(List.of())
                .thenReturn(List.of("Listrik", "WIFI", "IPL"));

        service.remindIfDue(LocalDate.of(2026, 12, 3));
        service.remindIfDue(LocalDate.of(2026, 12, 4));

        verify(notificationService).sendBillReminder(List.of("Listrik", "WIFI", "IPL"), "December 2026");
    }

    @Test
    void configuredBudgetList_shouldBeTrimmedAndDeduplicatedCaseInsensitively() {
        service = createService(true, " Listrik, wifi , LISTRIK, IPL, ", Clock.systemUTC());
        when(expenseRepository.findBudgetNamesWithExpenses(
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2027, 1, 1, 0, 0)))
                .thenReturn(List.of("listrik"));

        service.remindIfDue(LocalDate.of(2026, 12, 3));

        verify(notificationService).sendBillReminder(List.of("wifi", "IPL"), "December 2026");
    }

    @Test
    void emptyBudgetList_shouldDisableReminder() {
        service = createService(true, " , ", Clock.systemUTC());

        service.remindIfDue(LocalDate.of(2026, 12, 3));

        verifyNoInteractions(expenseRepository, notificationService);
    }

    @Test
    void disabledReminder_shouldNotCheckOrSend() {
        service = createService(false, "Listrik,WIFI,IPL", Clock.systemUTC());

        service.remindIfDue(LocalDate.of(2026, 12, 3));

        verifyNoInteractions(expenseRepository, notificationService);
    }
}
