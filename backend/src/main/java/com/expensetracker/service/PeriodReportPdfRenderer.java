package com.expensetracker.service;

import com.expensetracker.data.ExpenseData;
import com.expensetracker.model.BudgetTransferResponse;
import com.expensetracker.model.PeriodReportData;
import com.expensetracker.model.PeriodReportStatistics;
import com.expensetracker.model.PeriodReportStatistics.BudgetCategoryTotal;
import com.expensetracker.model.PeriodReportStatistics.BudgetStat;
import com.expensetracker.model.PeriodReportStatistics.BudgetStatus;
import com.expensetracker.model.PeriodReportStatistics.CategoryTotal;
import com.expensetracker.model.PeriodReportStatistics.SavingsStat;
import com.expensetracker.model.SavingsTransactionResponse;
import com.expensetracker.model.TopUpResponse;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;
import org.xhtmlrenderer.pdf.ITextRenderer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Service
public class PeriodReportPdfRenderer {

    private static final String FONT_DIRECTORY = "/usr/share/fonts/truetype/dejavu";

    public byte[] render(PeriodReportData data, PeriodReportStatistics stats) {
        String html = buildHtml(data, stats);
        byte[] pdf = renderPdf(html);
        return stampPageNumbers(pdf);
    }

    String buildHtml(PeriodReportData data, PeriodReportStatistics stats) {
        StringBuilder html = new StringBuilder(16384);
        html.append("<!DOCTYPE html><html xmlns=\"http://www.w3.org/1999/xhtml\"><head>")
                .append("<meta http-equiv=\"Content-Type\" content=\"text/html; charset=UTF-8\"/>")
                .append("<title>Laporan Pengeluaran</title>")
                .append("<style>")
                .append("@page { size: A4; margin: 16mm 13mm 18mm 13mm; }")
                .append("body { font-family: 'DejaVu Sans', Helvetica, Arial, sans-serif; font-size: 9pt; color: #222222; line-height: 1.35; }")
                .append("h1 { font-size: 20pt; margin: 0 0 4pt 0; }")
                .append("h2 { font-size: 12pt; margin: 14pt 0 6pt 0; border-bottom: 1pt solid #d0d0d0; padding-bottom: 3pt; }")
                .append("h3 { font-size: 10pt; margin: 10pt 0 4pt 0; }")
                .append(".subtitle { color: #555555; font-size: 10pt; }")
                .append(".muted { color: #666666; font-size: 8pt; }")
                .append(".note { font-size: 8pt; color: #555555; margin: 4pt 0; }")
                .append(".badge { display: inline-block; padding: 2pt 5pt; border: 1pt solid #cccccc; font-size: 8pt; }")
                .append(".warn { color: #a00020; font-weight: bold; }")
                .append(".ok { color: #146c2e; font-weight: bold; }")
                .append("table { width: 100%; border-collapse: collapse; margin: 4pt 0 8pt 0; -fs-table-paginate: paginate; }")
                .append("thead { display: table-header-group; }")
                .append("th { text-align: left; font-size: 8pt; background: #f1f1f1; padding: 3pt 4pt; border-bottom: 1pt solid #bbbbbb; vertical-align: bottom; white-space: normal; line-height: 1.2; word-wrap: break-word; }")
                .append("td { font-size: 8pt; padding: 3pt 4pt; border-bottom: 0.5pt solid #e3e3e3; vertical-align: top; }")
                .append(".amount { text-align: right; }")
                .append("td.amount { white-space: nowrap; }")
                .append(".percent { text-align: right; white-space: nowrap; }")
                .append(".center { text-align: center; }")
                .append("ul { margin: 3pt 0 8pt 14pt; padding: 0; }")
                .append("li { margin-bottom: 3pt; }")
                .append(".summary-grid td { border: none; padding: 2pt 4pt; }")
                .append(".summary-grid .label { color: #666666; }")
                .append(".summary-grid .value { text-align: right; font-weight: bold; }")
                .append(".page-break { page-break-before: always; }")
                .append(".keep { page-break-inside: avoid; }")
                .append(".desc { color: #555555; font-size: 7.5pt; }")
                .append(".deleted td { color: #888888; }")
                .append(".deleted .amount { text-decoration: line-through; }")
                .append(".deleted-label { color: #a00020; font-weight: bold; }")
                .append(".status-detail { white-space: nowrap; }")
                .append(".negative { color: #a00020; font-weight: bold; }")
                .append(".budget-table { table-layout: fixed; }")
                .append(".budget-table th { white-space: normal; }")
                .append(".budget-table tr { page-break-inside: avoid; }")
                .append(".col-budget-name { width: 15%; }")
                .append(".col-budget-opening { width: 12%; }")
                .append(".col-budget-added { width: 16%; }")
                .append(".col-budget-transfer { width: 12%; }")
                .append(".col-budget-used { width: 13%; }")
                .append(".col-budget-ending { width: 14%; }")
                .append(".col-budget-status { width: 18%; }")
                .append(".date { white-space: nowrap; }")
                .append(".col-date { width: 17%; }")
                .append(".col-budget { width: 15%; }")
                .append(".col-category { width: 14%; }")
                .append(".col-amount { width: 12%; }")
                .append(".savings-table { table-layout: fixed; }")
                .append(".savings-table tr { page-break-inside: avoid; }")
                .append(".col-savings-name { width: 26%; }")
                .append(".col-savings-amount { width: 18.5%; }")
                .append("</style></head><body>");

        appendHeader(html, data, stats);
        appendExecutiveSummary(html, data, stats);
        appendExpenseBreakdown(html, stats);
        appendBudgetOverview(html, stats);
        appendSavingsOverview(html, stats);
        appendInsights(html, stats);
        appendTransactions(html, data, stats);
        appendTopUps(html, data, stats);
        appendTransfers(html, data);
        appendSavingsTransactions(html, data, stats);

        html.append("</body></html>");
        return html.toString();
    }

    private void appendHeader(StringBuilder html, PeriodReportData data, PeriodReportStatistics stats) {
        html.append("<h1>Laporan Pengeluaran</h1>")
                .append("<div class=\"subtitle\">Periode ").append(h(data.period())).append("</div>")
                .append("<div class=\"muted\">")
                .append(h(ReportFormat.date(data.startDate()))).append(" - ")
                .append(h(ReportFormat.date(data.endDate())))
                .append(" &#160; | &#160; Dibuat ")
                .append(h(ReportFormat.dateTime(data.generatedAt())))
                .append(" (").append(h(data.timeZone())).append(")")
                .append("</div>");
        if (stats.integrity().ok()) {
            html.append("<p><span class=\"badge ok\">Terekonsiliasi dengan database</span> ")
                    .append("<span class=\"muted\">").append(stats.transactionCount())
                    .append(" transaksi, ").append(h(ReportFormat.rupiah(stats.expenseTotal())))
                    .append("</span></p>");
        } else {
            html.append("<p><span class=\"badge warn\">Peringatan integritas data</span> ")
                    .append("<span class=\"muted\">total/klasifikasi tanggal perlu ditinjau</span></p>");
        }
    }

    private void appendExecutiveSummary(StringBuilder html, PeriodReportData data, PeriodReportStatistics stats) {
        html.append("<h2>Ringkasan Eksekutif</h2>")
                .append("<table class=\"summary-grid keep\">")
                .append(summaryRow("Periode laporan", data.period()))
                .append(summaryRow("Total pengeluaran", ReportFormat.rupiah(stats.expenseTotal())))
                .append(summaryRow("Jumlah transaksi", String.valueOf(stats.transactionCount())))
                .append(summaryRow("Rata-rata per hari", ReportFormat.rupiah(stats.averageDailyExpense())
                        + " selama " + stats.periodDays() + " hari"))
                .append(summaryRow("Total uang ditambahkan", ReportFormat.rupiah(stats.topUpTotal())
                        + " (tidak termasuk pengeluaran)"))
                .append(stats.savings().isEmpty() ? ""
                        : summaryRow("Total saldo tabungan akhir periode",
                                ReportFormat.rupiah(stats.savingsTotal())))
                .append("</table>");

        html.append("<h3>Kategori pengeluaran terbesar</h3>");
        if (stats.categories().isEmpty()) {
            html.append("<p class=\"muted\">Tidak ada kategori dengan pengeluaran pada periode ini.</p>");
        } else {
            html.append("<table class=\"keep\"><thead><tr><th>Kategori</th><th class=\"center\">Trx</th>")
                    .append("<th class=\"amount\">Nominal</th><th class=\"percent\">% dari total</th></tr></thead><tbody>");
            for (CategoryTotal category : stats.categories().stream().limit(5).toList()) {
                html.append("<tr><td>").append(h(category.category())).append("</td>")
                        .append("<td class=\"center\">").append(category.count()).append("</td>")
                        .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(category.amount()))).append("</td>")
                        .append("<td class=\"percent\">").append(h(ReportFormat.percent(category.percent()))).append("</td></tr>");
            }
            html.append("</tbody></table>");
        }

        long negative = stats.budgets().stream().filter(b -> b.status() == BudgetStatus.NEGATIVE).count();
        long low = stats.budgets().stream().filter(b -> b.status() == BudgetStatus.LOW).count();
        long noThreshold = stats.budgets().stream()
                .filter(b -> b.status() == BudgetStatus.NO_THRESHOLD).count();
        html.append("<h3>Kondisi budget</h3><ul>");
        for (String condition : budgetConditionLines(negative, low, noThreshold, stats.budgets().size())) {
            html.append("<li>").append(h(condition)).append("</li>");
        }
        html.append("</ul>");

        appendList(html, "Temuan Utama", stats.observations());
    }

    private void appendExpenseBreakdown(StringBuilder html, PeriodReportStatistics stats) {
        html.append("<h2>Rincian Pengeluaran</h2>");
        html.append("<h3>Per budget dan kategori</h3>");
        if (stats.budgetCategories().isEmpty()) {
            html.append("<p class=\"muted\">Tidak ada pengeluaran pada periode ini.</p>");
        } else {
            html.append("<table><thead><tr><th>Budget</th><th>Kategori</th><th class=\"center\">Trx</th>")
                    .append("<th class=\"amount\">Nominal</th><th class=\"percent\">% dari total</th></tr></thead><tbody>");
            for (BudgetCategoryTotal item : stats.budgetCategories()) {
                html.append("<tr><td>").append(h(item.budget())).append("</td>")
                        .append("<td>").append(h(item.category())).append("</td>")
                        .append("<td class=\"center\">").append(item.count()).append("</td>")
                        .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(item.amount()))).append("</td>")
                        .append("<td class=\"percent\">").append(h(ReportFormat.percent(item.percent()))).append("</td></tr>");
            }
            html.append("</tbody></table>");
        }

        html.append("<h3>Peringkat kategori</h3>");
        if (stats.categories().isEmpty()) {
            html.append("<p class=\"muted\">Tidak ada kategori dengan pengeluaran pada periode ini.</p>");
        } else {
            html.append("<table><thead><tr><th>Kategori</th><th class=\"center\">Budget</th><th class=\"center\">Trx</th>")
                    .append("<th class=\"amount\">Nominal</th><th class=\"percent\">% dari total</th></tr></thead><tbody>");
            for (CategoryTotal item : stats.categories()) {
                html.append("<tr><td>").append(h(item.category())).append("</td>")
                        .append("<td class=\"center\">").append(item.budgetCount()).append("</td>")
                        .append("<td class=\"center\">").append(item.count()).append("</td>")
                        .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(item.amount()))).append("</td>")
                        .append("<td class=\"percent\">").append(h(ReportFormat.percent(item.percent()))).append("</td></tr>");
            }
            html.append("</tbody></table>");
        }
    }

    private void appendBudgetOverview(StringBuilder html, PeriodReportStatistics stats) {
        html.append("<h2>Ringkasan Budget</h2>");
        if (stats.budgets().isEmpty()) {
            html.append("<p class=\"muted\">Tidak ada budget aktif.</p>");
            return;
        }

        long negative = stats.budgets().stream().filter(b -> b.status() == BudgetStatus.NEGATIVE).count();
        long nonNegative = stats.budgets().size() - negative;

        long totalTransfers = stats.budgets().stream().mapToLong(BudgetStat::transfersIn).sum();

        html.append("<div class=\"keep\"><table class=\"summary-grid\">")
                .append(summaryRow("Budget dengan saldo minus", String.valueOf(negative)))
                .append(summaryRow("Budget dengan saldo nol atau lebih", String.valueOf(nonNegative)))
                .append(summaryRow("Total uang ditambahkan periode ini",
                        ReportFormat.rupiah(stats.topUpTotal())))
                .append(summaryRow("Total uang dipakai periode ini",
                        ReportFormat.rupiah(stats.expenseTotal())));
        if (totalTransfers > 0) {
            html.append(summaryRow("Total transfer budget periode ini",
                    ReportFormat.rupiah(totalTransfers)));
        }
        html.append("</table></div>");

        html.append("<p class=\"note\"><strong>Cara membaca angka:</strong> ")
                .append("<strong>Saldo awal periode</strong> adalah saldo budget pada awal periode, sama dengan ")
                .append("saldo akhir periode sebelumnya. <strong>Uang yang ditambahkan</strong> adalah dana yang ")
                .append("dialokasikan ke budget tersebut selama periode laporan, bukan pengeluaran atau ")
                .append("pemasukan. <strong>Uang yang dipakai</strong> adalah pengeluaran dari budget tersebut selama ")
                .append("periode laporan. <strong>Transfer bersih</strong> adalah selisih transfer budget masuk dan ")
                .append("keluar selama periode laporan. <strong>Sisa saldo akhir periode</strong> adalah saldo budget pada hari ")
                .append("terakhir periode, sebelum transaksi periode berikutnya. Dengan begitu: ")
                .append("saldo awal + uang ditambahkan + transfer bersih - uang dipakai = saldo akhir periode. ")
                .append("Penyesuaian saldo manual tidak dapat dilacak. ")
                .append("Saldo bertanda minus berarti budget sudah melewati saldo yang tersedia.</p>");

        html.append("<table class=\"budget-table\"><thead><tr><th class=\"col-budget-name\">Nama budget</th>")
                .append("<th class=\"amount col-budget-opening\">Saldo awal periode</th>")
                .append("<th class=\"amount col-budget-added\">Uang yang ditambahkan selama periode</th>")
                .append("<th class=\"amount col-budget-transfer\">Transfer bersih selama periode</th>")
                .append("<th class=\"amount col-budget-used\">Uang yang dipakai selama periode</th>")
                .append("<th class=\"amount col-budget-ending\">Sisa saldo akhir periode</th>")
                .append("<th class=\"col-budget-status\">Kondisi budget</th></tr></thead><tbody>");
        for (BudgetStat budget : stats.budgets()) {
            long netTransfer = budget.transfersIn() - budget.transfersOut();
            html.append("<tr><td>").append(h(budget.budget())).append("</td>")
                    .append("<td class=\"amount")
                    .append(budget.openingBalance() < 0 ? " negative" : "")
                    .append("\">").append(h(ReportFormat.rupiah(budget.openingBalance()))).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(budget.topUps()))).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(netTransfer))).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(budget.expenses()))).append("</td>")
                    .append("<td class=\"amount")
                    .append(budget.balance() < 0 ? " negative" : "")
                    .append("\">").append(h(ReportFormat.rupiah(budget.balance()))).append("</td>")
                    .append("<td>").append(budgetStatusCell(budget)).append("</td></tr>");
        }
        html.append("</tbody></table>");
    }

    private void appendSavingsOverview(StringBuilder html, PeriodReportStatistics stats) {
        if (stats.savings().isEmpty()) {
            return;
        }
        html.append("<h2>Tabungan</h2>");
        html.append("<div class=\"keep\"><table class=\"summary-grid\">")
                .append(summaryRow("Total saldo tabungan akhir periode",
                        ReportFormat.rupiah(stats.savingsTotal())))
                .append(summaryRow("Total setoran periode ini",
                        ReportFormat.rupiah(stats.savingsDepositTotal())))
                .append(summaryRow("Total penarikan periode ini",
                        ReportFormat.rupiah(stats.savingsWithdrawalTotal())))
                .append("</table></div>");
        html.append("<p class=\"note\"><strong>Cara membaca angka:</strong> ")
                .append("<strong>Saldo awal periode</strong> adalah saldo tabungan pada awal periode. ")
                .append("<strong>Setoran</strong> menambah saldo tabungan dan <strong>penarikan</strong> ")
                .append("mengurangi saldo tabungan. Tabungan berdiri sendiri dan tidak mengurangi saldo budget. ")
                .append("Dengan begitu: saldo awal + setoran - penarikan = saldo akhir periode. ")
                .append("Penyesuaian saldo manual dicatat sebagai transaksi setoran atau penarikan.</p>");

        html.append("<table class=\"savings-table\"><thead><tr><th class=\"col-savings-name\">Nama tabungan</th>")
                .append("<th class=\"amount col-savings-amount\">Saldo awal periode</th>")
                .append("<th class=\"amount col-savings-amount\">Setoran selama periode</th>")
                .append("<th class=\"amount col-savings-amount\">Penarikan selama periode</th>")
                .append("<th class=\"amount col-savings-amount\">Saldo akhir periode</th></tr></thead><tbody>");
        for (SavingsStat savings : stats.savings()) {
            html.append("<tr><td>").append(h(savings.savings())).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(savings.openingBalance()))).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(savings.deposits()))).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(savings.withdrawals()))).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(savings.balance()))).append("</td></tr>");
        }
        html.append("<tr><td><strong>Total</strong></td>")
                .append("<td class=\"amount\"><strong>")
                .append(h(ReportFormat.rupiah(stats.savingsTotal() - stats.savingsDepositTotal()
                        + stats.savingsWithdrawalTotal())))
                .append("</strong></td><td class=\"amount\"><strong>")
                .append(h(ReportFormat.rupiah(stats.savingsDepositTotal())))
                .append("</strong></td><td class=\"amount\"><strong>")
                .append(h(ReportFormat.rupiah(stats.savingsWithdrawalTotal())))
                .append("</strong></td><td class=\"amount\"><strong>")
                .append(h(ReportFormat.rupiah(stats.savingsTotal())))
                .append("</strong></td></tr></tbody></table>");
    }

    private void appendInsights(StringBuilder html, PeriodReportStatistics stats) {
        html.append("<h2>Analisis Keuangan</h2>");
        appendList(html, "Rekomendasi", stats.recommendations());

        if (!stats.largestTransactions().isEmpty()) {
            html.append("<h3>Transaksi terbesar</h3>")
                    .append("<table class=\"keep\"><thead><tr><th class=\"col-date\">Tanggal</th><th>Transaksi</th>")
                    .append("<th class=\"col-budget\">Budget</th><th class=\"amount col-amount\">Nominal</th></tr></thead><tbody>");
            for (ExpenseData expense : stats.largestTransactions()) {
                html.append("<tr><td class=\"date\">").append(nowrap(ReportFormat.expenseDateTime(expense.dateTime()))).append("</td>")
                        .append("<td>").append(h(expense.name())).append("</td>")
                        .append("<td>").append(h(expense.budgetName())).append("</td>")
                        .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(expense.amount()))).append("</td></tr>");
            }
            html.append("</tbody></table>");
        }
    }

    private void appendTransactions(StringBuilder html, PeriodReportData data, PeriodReportStatistics stats) {
        html.append("<div class=\"page-break\"></div><h2>Lampiran A: Daftar Transaksi</h2>");
        html.append("<p class=\"muted\">Daftar lengkap pengeluaran yang tidak dihapus pada periode ini. ")
                .append("Transaksi: ").append(stats.transactionCount()).append(", total: ")
                .append(h(ReportFormat.rupiah(stats.expenseTotal()))).append(".</p>");
        if (data.expenses().isEmpty()) {
            html.append("<p class=\"muted\">Tidak ada transaksi pada periode ini.</p>");
            return;
        }
        html.append("<table><thead><tr><th class=\"col-date\">Tanggal</th><th>Transaksi</th><th class=\"col-budget\">Budget</th>")
                .append("<th class=\"col-category\">Kategori</th><th class=\"amount col-amount\">Nominal</th></tr></thead><tbody>");
        for (ExpenseData expense : data.expenses()) {
            html.append("<tr><td class=\"date\">").append(nowrap(ReportFormat.expenseDateTime(expense.dateTime()))).append("</td>")
                    .append("<td>").append(h(expense.name()));
            if (expense.description() != null && !expense.description().isBlank()) {
                List<String> descriptionItems = descriptionItems(expense.description());
                if (descriptionItems.isEmpty()) {
                    html.append("<div class=\"desc\">").append(h(expense.description())).append("</div>");
                } else {
                    html.append("<ul class=\"desc\">");
                    for (String item : descriptionItems) {
                        html.append("<li>").append(h(item)).append("</li>");
                    }
                    html.append("</ul>");
                }
            }
            html.append("</td><td>").append(h(expense.budgetName())).append("</td>")
                    .append("<td>").append(expense.categoryName() == null || expense.categoryName().isBlank()
                            ? "Tanpa Kategori" : h(expense.categoryName())).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(expense.amount()))).append("</td></tr>");
        }
        html.append("<tr><td colspan=\"4\"><strong>Total</strong></td><td class=\"amount\"><strong>")
                .append(h(ReportFormat.rupiah(stats.expenseTotal()))).append("</strong></td></tr>")
                .append("</tbody></table>");
    }

    private void appendTopUps(StringBuilder html, PeriodReportData data, PeriodReportStatistics stats) {
        html.append("<h2>Lampiran B: Uang yang Ditambahkan</h2>");
        if (data.topUps().isEmpty()) {
            html.append("<p class=\"muted\">Tidak ada uang yang ditambahkan pada periode ini.</p>");
            return;
        }
        html.append("<table><thead><tr><th class=\"col-date\">Tanggal</th><th class=\"col-budget\">Budget</th><th class=\"amount col-amount\">Nominal</th>")
                .append("<th>Deskripsi</th></tr></thead><tbody>");
        int deletedCount = 0;
        long deletedTotal = 0;
        for (TopUpResponse topUp : data.topUps()) {
            boolean deleted = topUp.deletedAt() != null;
            long amount = topUp.amount() == null ? 0 : topUp.amount();
            if (deleted) {
                deletedCount++;
                deletedTotal += amount;
            }
            html.append("<tr").append(deleted ? " class=\"deleted\"" : "").append("><td class=\"date\">")
                    .append(nowrap(ReportFormat.expenseDateTime(topUp.dateTime()))).append("</td>")
                    .append("<td>").append(h(topUp.budget())).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(amount))).append("</td>")
                    .append("<td>");
            if (deleted) {
                html.append("<span class=\"deleted-label\">Dihapus</span> ")
                        .append(topUp.deletedAt()).append(" ");
            }
            html.append(h(topUp.description())).append("</td></tr>");
        }
        html.append("<tr><td colspan=\"2\"><strong>Total</strong></td><td class=\"amount\"><strong>")
                .append(h(ReportFormat.rupiah(stats.topUpTotal()))).append("</strong></td><td></td></tr>")
                .append("</tbody></table>");
        if (deletedCount > 0) {
            html.append("<p class=\"note\">").append(deletedCount)
                    .append(" top-up berlabel Dihapus (total ")
                    .append(h(ReportFormat.rupiah(deletedTotal)))
                    .append(") tidak dihitung dalam total maupun laporan keuangan periode ini.</p>");
        }
    }

    private void appendTransfers(StringBuilder html, PeriodReportData data) {
        if (data.transfers().isEmpty()) {
            return;
        }
        html.append("<h2>Lampiran C: Transfer Budget</h2>");
        html.append("<table><thead><tr><th class=\"col-date\">Tanggal</th><th>Dari Budget</th>")
                .append("<th>Ke Budget</th><th class=\"amount col-amount\">Nominal</th>")
                .append("<th>Deskripsi</th></tr></thead><tbody>");
        int deletedCount = 0;
        long deletedTotal = 0;
        long activeTotal = 0;
        for (BudgetTransferResponse transfer : data.transfers()) {
            boolean deleted = transfer.deletedAt() != null;
            long amount = transfer.amount() == null ? 0 : transfer.amount();
            if (deleted) {
                deletedCount++;
                deletedTotal += amount;
            } else {
                activeTotal += amount;
            }
            html.append("<tr").append(deleted ? " class=\"deleted\"" : "").append("><td class=\"date\">")
                    .append(nowrap(ReportFormat.expenseDateTime(transfer.dateTime()))).append("</td>")
                    .append("<td>").append(h(transfer.fromBudget())).append("</td>")
                    .append("<td>").append(h(transfer.toBudget())).append("</td>")
                    .append("<td class=\"amount\">").append(h(ReportFormat.rupiah(amount))).append("</td>")
                    .append("<td>");
            if (deleted) {
                html.append("<span class=\"deleted-label\">Dihapus</span> ")
                        .append(transfer.deletedAt()).append(" ");
            }
            html.append(h(transfer.description())).append("</td></tr>");
        }
        html.append("<tr><td colspan=\"3\"><strong>Total</strong></td><td class=\"amount\"><strong>")
                .append(h(ReportFormat.rupiah(activeTotal))).append("</strong></td><td></td></tr>")
                .append("</tbody></table>");
        html.append("<p class=\"note\">Transfer budget hanya memindahkan saldo antar budget, "
                + "bukan pengeluaran atau pemasukan.</p>");
        if (deletedCount > 0) {
            html.append("<p class=\"note\">").append(deletedCount)
                    .append(" transfer berlabel Dihapus (total ")
                    .append(h(ReportFormat.rupiah(deletedTotal)))
                    .append(") tidak dihitung dalam total maupun laporan keuangan periode ini.</p>");
        }
    }

    private void appendSavingsTransactions(StringBuilder html, PeriodReportData data, PeriodReportStatistics stats) {
        if (data.savingsTransactions().isEmpty()) {
            return;
        }
        html.append("<h2>Lampiran D: Mutasi Tabungan</h2>");
        html.append("<table><thead><tr><th class=\"col-date\">Tanggal</th><th>Tabungan</th>")
                .append("<th>Jenis</th><th class=\"amount col-amount\">Nominal</th>")
                .append("<th>Deskripsi</th></tr></thead><tbody>");
        int deletedCount = 0;
        long deletedTotal = 0;
        for (SavingsTransactionResponse transaction : data.savingsTransactions()) {
            boolean deleted = transaction.deletedAt() != null;
            boolean deposit = SavingsService.DEPOSIT.equals(transaction.type());
            long amount = transaction.amount() == null ? 0 : transaction.amount();
            if (deleted) {
                deletedCount++;
                deletedTotal += amount;
            }
            html.append("<tr").append(deleted ? " class=\"deleted\"" : "").append("><td class=\"date\">")
                    .append(nowrap(ReportFormat.expenseDateTime(transaction.dateTime()))).append("</td>")
                    .append("<td>").append(h(transaction.savings())).append("</td>")
                    .append("<td>").append(deposit ? "Setoran" : "Penarikan").append("</td>")
                    .append("<td class=\"amount\">").append(deposit ? "+" : "-")
                    .append(h(ReportFormat.rupiah(amount))).append("</td>")
                    .append("<td>");
            if (deleted) {
                html.append("<span class=\"deleted-label\">Dihapus</span> ")
                        .append(transaction.deletedAt()).append(" ");
            }
            html.append(h(transaction.description())).append("</td></tr>");
        }
        html.append("<tr><td colspan=\"3\"><strong>Total setoran</strong></td><td class=\"amount\"><strong>+")
                .append(h(ReportFormat.rupiah(stats.savingsDepositTotal())))
                .append("</strong></td><td></td></tr>")
                .append("<tr><td colspan=\"3\"><strong>Total penarikan</strong></td><td class=\"amount\"><strong>-")
                .append(h(ReportFormat.rupiah(stats.savingsWithdrawalTotal())))
                .append("</strong></td><td></td></tr>")
                .append("</tbody></table>");
        html.append("<p class=\"note\">Mutasi tabungan tidak mempengaruhi saldo budget maupun pengeluaran periode.</p>");
        if (deletedCount > 0) {
            html.append("<p class=\"note\">").append(deletedCount)
                    .append(" mutasi berlabel Dihapus (total ")
                    .append(h(ReportFormat.rupiah(deletedTotal)))
                    .append(") tidak dihitung dalam total maupun laporan keuangan periode ini.</p>");
        }
    }

    private static void appendList(StringBuilder html, String title, List<String> items) {
        html.append("<h3>").append(h(title)).append("</h3><ul>");
        for (String item : items) {
            html.append("<li>").append(h(item)).append("</li>");
        }
        html.append("</ul>");
    }

    static List<String> descriptionItems(String description) {
        List<String> items = new ArrayList<>();
        for (String part : description.split(",")) {
            String item = part.trim();
            if (!item.isEmpty()) {
                items.add(item);
            }
        }
        return items.size() >= 2 ? items : List.of();
    }

    private static String summaryRow(String label, String value) {
        return "<tr><td class=\"label\">" + h(label) + "</td><td class=\"value\">" + h(value) + "</td></tr>";
    }

    private static String budgetStatusCell(BudgetStat budget) {
        return switch (budget.status()) {
            case NEGATIVE -> "<span class=\"warn\">Saldo Minus</span>";
            case LOW -> "<span class=\"warn\">Saldo Menipis</span><div class=\"desc status-detail\">"
                    + "Batas " + h(ReportFormat.rupiah(budget.alertThreshold())) + "</div>";
            case OK -> "<span class=\"ok\">Saldo Tersedia</span>";
            case NO_THRESHOLD -> "<span class=\"ok\">Saldo Tersedia</span>"
                    + "<div class=\"desc status-detail\">Batas belum diatur</div>";
        };
    }

    private static List<String> budgetConditionLines(long negative, long low, long noThreshold, int budgetCount) {
        List<String> lines = new ArrayList<>();
        if (budgetCount == 0) {
            lines.add("Belum ada budget yang bisa diringkas. Tambahkan budget untuk mulai memantau pengeluaran.");
            return lines;
        }
        if (negative > 0) {
            lines.add(negative + " budget memiliki saldo minus. Periksa pengeluaran dan kondisi saldo "
                    + "budget tersebut.");
        }
        if (low > 0) {
            lines.add(low + " budget perlu mulai dihemat. Saldonya sudah di bawah batas pengingat "
                    + "yang ditentukan.");
        }
        if (noThreshold > 0) {
            lines.add(noThreshold + " budget belum memiliki batas pengingat saldo rendah. Atur batasnya "
                    + "agar kamu mendapat pengingat saat saldo mulai menipis.");
        }
        if (negative == 0 && low == 0 && noThreshold == 0) {
            lines.add("Semua budget masih di atas atau sama dengan batas pengingat saldo rendah. "
                    + "Tetap pantau pengeluaran agar saldo tidak cepat habis.");
        }
        return lines;
    }

    private static byte[] renderPdf(String html) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ITextRenderer renderer = new ITextRenderer();
            registerFont(renderer, "DejaVuSans.ttf");
            registerFont(renderer, "DejaVuSans-Bold.ttf");
            renderer.setDocumentFromString(html);
            renderer.layout();
            renderer.createPDF(output);
            return output.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Gagal membuat PDF laporan periode", e);
        }
    }

    private static void registerFont(ITextRenderer renderer, String fileName) throws IOException {
        Path path = Path.of(FONT_DIRECTORY, fileName);
        if (Files.isRegularFile(path)) {
            renderer.getFontResolver().addFont(path.toString(), true);
        }
    }

    private static byte[] stampPageNumbers(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            int pageCount = document.getNumberOfPages();
            PDFont font = pageNumberFont(document);
            for (int i = 0; i < pageCount; i++) {
                PDPage page = document.getPage(i);
                String text = "Halaman " + (i + 1) + " dari " + pageCount;
                float width = font.getStringWidth(text) / 1000f * 8;
                try (PDPageContentStream content = new PDPageContentStream(
                        document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    content.beginText();
                    content.setFont(font, 8);
                    content.newLineAtOffset((page.getMediaBox().getWidth() - width) / 2, 20);
                    content.showText(text);
                    content.endText();
                }
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Gagal menambahkan nomor halaman laporan", e);
        }
    }

    private static PDFont pageNumberFont(PDDocument document) throws IOException {
        Path path = Path.of(FONT_DIRECTORY, "DejaVuSans.ttf");
        if (Files.isRegularFile(path)) {
            try (InputStream input = Files.newInputStream(path)) {
                return PDType0Font.load(document, input, true);
            }
        }
        return new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    }

    private static String h(String value) {
        return escapeHtml(sanitize(value));
    }

    private static String nowrap(String value) {
        return h(value);
    }

    private static String sanitize(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder result = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            if (c == '\r' || c == '\n' || c == '\t') {
                result.append(' ');
            } else if (c >= 32 && c <= 255 && c != 127) {
                result.append(c);
            } else if (c == '\u2013' || c == '\u2014') {
                result.append('-');
            } else if (c == '\u2018' || c == '\u2019') {
                result.append('\'');
            } else if (c == '\u201c' || c == '\u201d') {
                result.append('"');
            } else if (c == '\u00a0') {
                result.append(' ');
            } else {
                result.append('?');
            }
        }
        return result.toString();
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
