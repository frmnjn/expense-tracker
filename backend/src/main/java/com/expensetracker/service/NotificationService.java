package com.expensetracker.service;

import com.expensetracker.config.MdcTask;
import com.expensetracker.config.TraceIdFilter;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.NumberFormat;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Mengirim notifikasi email ke microservice notifier (SMTP/Gmail) sebagai HTML.
 * Pengiriman dijalankan async (thread pool), sehingga tidak memperlambat request.
 * Fire-and-log: kegagalan mengirim tidak pernah menggagalkan operasi utama.
 */
@Service
public class NotificationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationService.class);
    private static final ThreadLocal<NumberFormat> RUPIAH =
            ThreadLocal.withInitial(() -> NumberFormat.getCurrencyInstance(new Locale("id", "ID")));

    private final HttpClient httpClient;
    private final String notifierUrl;
    private final String notifierToken;
    private final List<String> emails;
    private final boolean testMode;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);

    public NotificationService(@Value("${notify.notifier-url:}") String notifierUrl,
                               @Value("${notify.notifier-token:}") String notifierToken,
                               @Value("${notify.emails:}") String emails,
                               @Value("${notify.test-mode:false}") boolean testMode,
                               @Value("${notify.test-email:}") String testEmail) {
        this.notifierUrl = notifierUrl;
        this.notifierToken = notifierToken == null ? "" : notifierToken.trim();
        this.testMode = testMode;
        this.emails = resolveRecipients(emails, testMode, testEmail);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        if (testMode) {
            LOGGER.info("notification TEST MODE active, recipients={}", this.emails.size());
        }
    }

    private static List<String> resolveRecipients(String emails, boolean testMode, String testEmail) {
        if (testMode) {
            String email = cleanEmail(testEmail);
            return email.isBlank() ? List.of() : List.of(email);
        }
        if (emails == null || emails.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(emails.split(","))
                .map(NotificationService::cleanEmail)
                .filter(e -> !e.isBlank())
                .toList();
    }

    public void sendExpenseCreated(String name, String budget, long amount, String dateTime, long budgetBalance) {
        String body = buildEmail(
                "Expense recorded",
                "A new expense was added to your budget.",
                amount,
                "Amount",
                row("Name", name),
                row("Budget", budget),
                row("Date", dateTime),
                row("Remaining in " + budget, rupiah(budgetBalance)));
        send("💳 Expense recorded: " + name + " · " + rupiah(amount), body);
    }

    public void sendBudgetAlert(String budget, long balance, long threshold) {
        String body = buildEmail(
                "Low balance alert",
                "Your budget is getting low.",
                balance,
                "Current balance",
                row("Budget", budget),
                row("Threshold", rupiah(threshold)),
                row("Shortfall", rupiah(balance - threshold)));
        send("⚠️ Low balance: " + budget, body);
    }

    public void sendTopUp(String budget, long amount, long newBalance) {
        String body = buildEmail(
                "Top-up received",
                "Your budget balance has been topped up.",
                amount,
                "Amount added",
                row("Budget", budget),
                row("New balance", rupiah(newBalance)));
        send("💰 Top-up: " + budget + " +" + rupiah(amount), body);
    }

    public void sendBudgetCreated(String name, long balance, long alertThreshold) {
        String body = buildEmail(
                "New budget created",
                "A new budget is ready to use.",
                balance,
                "Initial balance",
                row("Budget", name),
                row("Alert threshold", alertThreshold > 0 ? rupiah(alertThreshold) : "Disabled"));
        send("🎉 New budget: " + name, body);
    }

    public void sendBatchCreated(long total, int count, String dateTime, Map<String, Long> byBudget) {
        String[] breakdown = byBudget.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> row(e.getKey(), rupiah(e.getValue())))
                .toArray(String[]::new);
        String[] rows = new String[breakdown.length + 1];
        rows[0] = row("Date", dateTime);
        System.arraycopy(breakdown, 0, rows, 1, breakdown.length);
        String body = buildEmail(
                "Expenses recorded from scan",
                count + " expense(s) created from a scanned invoice.",
                total,
                "Total",
                rows);
        send("📋 Expenses recorded: " + rupiah(total), body);
    }

    public void sendPeriodReport(String period, String dateRange, long total, int count, long topUpTotal,
                                 byte[] pdf, String fileName) {
        String body = buildEmail(
                "Period report",
                "Attached is the PDF report for " + period + ".",
                total,
                "Total expenses",
                row("Period", period),
                row("Date range", dateRange),
                row("Transactions", String.valueOf(count)),
                row("Total top-ups", rupiah(topUpTotal)));
        send("📊 Period report: " + period, body, new Attachment(fileName, pdf));
    }

    public void sendBillReminder(List<String> bills, String month) {
        String[] rows = new String[bills.size() + 1];
        rows[0] = row("Month", month);
        for (int i = 0; i < bills.size(); i++) {
            rows[i + 1] = row(bills.get(i), "Not recorded yet");
        }
        String body = buildEmailWithFooter(
                "Monthly bill reminder",
                "These bills have no payment record yet this month.",
                String.valueOf(bills.size()),
                "Pending bills",
                "Automated message from Expense Tracker. Replies to this address are not monitored.",
                rows);
        send("🔔 Bills not recorded: " + String.join(", ", bills), body);
    }

    private void send(String subject, String body) {
        send(subject, body, null);
    }

    private void send(String subject, String body, Attachment attachment) {
        if (notifierUrl == null || notifierUrl.isBlank() || emails.isEmpty()) {
            return;
        }
        StringBuilder json = new StringBuilder("{\"to\":")
                .append(toJsonArray(emails))
                .append(",\"subject\":").append(toJsonString(subject))
                .append(",\"body\":").append(toJsonString(body))
                .append(",\"contentType\":\"text/html\"");
        if (attachment != null) {
            json.append(",\"attachments\":[{\"filename\":")
                    .append(toJsonString(attachment.fileName()))
                    .append(",\"contentBase64\":")
                    .append(toJsonString(Base64.getEncoder().encodeToString(attachment.content())))
                    .append("}]");
        }
        json.append("}");
        String payload = json.toString();
        executor.execute(MdcTask.wrap(() -> doSend(payload)));
    }

    private void doSend(String json) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(notifierUrl + "/send"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("X-Notifier-Token", notifierToken)
                    .POST(HttpRequest.BodyPublishers.ofString(json));
            String traceId = MDC.get(TraceIdFilter.MDC_TRACE_ID);
            if (traceId != null && !traceId.isBlank()) {
                builder.header(TraceIdFilter.TRACE_HEADER, traceId);
            }
            HttpRequest request = builder.build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 300) {
                LOGGER.warn("notification send failed: status={} body={}", response.statusCode(), response.body());
            }
        } catch (Exception e) {
            LOGGER.warn("notification send error: {}", e.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    private static String cleanEmail(String value) {
        return value.trim().replace("\"", "");
    }

    private static String buildEmail(String title, String subtitle, long heroAmount, String heroLabel,
                                     String... rows) {
        return buildEmailWithFooter(title, subtitle, rupiah(heroAmount), heroLabel,
                "Automated message from Expense Tracker. Replies to this address are not monitored.", rows);
    }

    private static String buildEmailWithFooter(String title, String subtitle, String heroText, String heroLabel,
                                               String footer, String... rows) {
        return "<!DOCTYPE html><html lang=\"en\"><body style=\"margin:0;padding:0;background:#f2f3f7\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\">"
                + "<tr><td align=\"center\" style=\"padding:28px 16px\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
                + "style=\"max-width:480px;width:100%;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',"
                + "Roboto,Helvetica,Arial,sans-serif\">"
                + "<tr><td style=\"background:#863bff;border-radius:12px 12px 0 0;padding:22px 24px;color:#ffffff\">"
                + "<div style=\"font-size:18px;font-weight:700\">" + htmlEscape(title) + "</div>"
                + "<div style=\"font-size:13px;opacity:.85;margin-top:2px\">" + htmlEscape(subtitle) + "</div>"
                + "</td></tr>"
                + "<tr><td style=\"background:#ffffff;border-radius:0 0 12px 12px;padding:24px\">"
                + "<div style=\"text-align:center;color:#9aa0a6;font-size:13px\">" + htmlEscape(heroLabel) + "</div>"
                + "<div style=\"text-align:center;color:#111111;font-size:32px;font-weight:800;margin:6px 0 20px\">"
                + htmlEscape(heroText) + "</div>"
                + buildRows(rows)
                + "<div style=\"border-top:1px solid #eeeeee;margin-top:20px;padding-top:14px;"
                + "color:#9aa0a6;font-size:12px;line-height:1.5\">"
                + htmlEscape(footer) + "</div>"
                + "</td></tr>"
                + "</table></td></tr></table></body></html>";
    }

    private static String buildRows(String[] rows) {
        StringBuilder sb = new StringBuilder();
        for (String r : rows) {
            if (r != null && !r.isBlank()) {
                sb.append(r);
            }
        }
        return sb.toString();
    }

    private static String row(String label, String value) {
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
                + "style=\"margin-bottom:10px\"><tr>"
                + "<td style=\"color:#9aa0a6;font-size:13px;padding-right:12px\">" + htmlEscape(label) + "</td>"
                + "<td style=\"text-align:right;color:#222222;font-size:13px;font-weight:600\">" + htmlEscape(value) + "</td>"
                + "</tr></table>";
    }

    private static String toJsonArray(List<String> values) {
        return values.stream().map(NotificationService::toJsonString).toList().toString();
    }

    private static String toJsonString(String value) {
        return "\"" + jsonEscape(value) + "\"";
    }

    private record Attachment(String fileName, byte[] content) {
    }

    private static String rupiah(long value) {
        return RUPIAH.get().format(value);
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }

    private static String htmlEscape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
