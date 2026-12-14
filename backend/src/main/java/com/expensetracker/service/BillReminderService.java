package com.expensetracker.service;

import com.expensetracker.data.ExpenseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Mengingatkan tagihan bulanan yang belum tercatat lewat email setiap hari
 * mulai tanggal 3 sampai expense-nya diinput.
 */
@Service
public class BillReminderService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BillReminderService.class);
    private static final int REMINDER_START_DAY = 3;
    private static final DateTimeFormatter MONTH_FORMAT =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    private final ExpenseRepository expenseRepository;
    private final NotificationService notificationService;
    private final Clock clock;
    private final boolean enabled;
    private final List<String> budgets;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public BillReminderService(ExpenseRepository expenseRepository,
                               NotificationService notificationService,
                               Clock clock,
                               @Value("${bill-reminder.enabled:true}") boolean enabled,
                               @Value("${bill-reminder.budgets:Listrik,WIFI,IPL}") String budgets,
                               @Value("${bill-reminder.zone:Asia/Jakarta}") String zone) {
        this.expenseRepository = expenseRepository;
        this.notificationService = notificationService;
        this.clock = clock.withZone(ZoneId.of(zone));
        this.enabled = enabled;
        this.budgets = parseBudgets(budgets);
    }

    @Scheduled(cron = "${bill-reminder.cron:0 0 8 * * *}", zone = "${bill-reminder.zone:Asia/Jakarta}")
    public void scheduledRemind() {
        if (!enabled) {
            return;
        }
        if (!running.compareAndSet(false, true)) {
            LOGGER.warn("bill reminder skipped: previous run still in progress");
            return;
        }
        try {
            remindIfDue(LocalDate.now(clock));
        } catch (Exception e) {
            LOGGER.error("bill reminder failed", e);
        } finally {
            running.set(false);
        }
    }

    public void remindIfDue(LocalDate today) {
        if (!enabled || budgets.isEmpty() || today.getDayOfMonth() < REMINDER_START_DAY) {
            return;
        }

        YearMonth month = YearMonth.from(today);
        LocalDateTime start = month.atDay(1).atStartOfDay();
        LocalDateTime end = month.plusMonths(1).atDay(1).atStartOfDay();
        Set<String> paidBudgets = expenseRepository.findBudgetNamesWithExpenses(start, end).stream()
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        List<String> missing = budgets.stream()
                .filter(name -> !paidBudgets.contains(name.toLowerCase(Locale.ROOT)))
                .toList();
        if (missing.isEmpty()) {
            LOGGER.info("bill reminder skipped: all bills recorded for {}", month);
            return;
        }

        notificationService.sendBillReminder(missing, month.atDay(1).format(MONTH_FORMAT));
        LOGGER.info("bill reminder sent: month={} pending={}", month, missing);
    }

    private static List<String> parseBudgets(String raw) {
        if (raw == null) {
            return List.of();
        }
        Map<String, String> unique = new LinkedHashMap<>();
        for (String part : raw.split(",")) {
            String name = part.trim();
            if (!name.isEmpty()) {
                unique.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
            }
        }
        return List.copyOf(unique.values());
    }
}
