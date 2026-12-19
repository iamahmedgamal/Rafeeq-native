package eg.rafeeq.app.expenses.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesExport
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.ExpensesPdf
import eg.rafeeq.app.expenses.ExpensesReport
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * The export block of the expenses screen (Expenses.jsx:263-267). Legacy renders nothing at all for a
 * non-pro member with an empty log, the note line for a non-pro member with rows, and the two buttons
 * for a pro member with rows. A cancelled share is not an error, so only a failed handoff shows the line.
 *
 * Both files are built on the device: the CSV by ExpensesCsv, the report by ExpensesReport + ExpensesPdf.
 * The handoff is the one FileExportIo the vault PDF already uses, so there is a single share sheet.
 */
@Composable
fun ExpensesExportCard(services: AppServices, rows: List<ExpensesLog.Expense>, period: ExpensesLog.Period?, todayKey: String) {
    if (rows.isEmpty()) return
    if (!services.entitlements.resolved) return
    val p = LocalRafeeq.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    if (!services.entitlements.pro) {
        RfCard {
            SectionTitle(ExpensesChrome.tr("تصدير المصروفات"))
            MutedText(ExpensesChrome.tr("تصدير CSV وتقرير PDF شهري متاحين للمشتركين."))
        }
        return
    }
    if (!services.exportIo.available()) return

    fun labels(data: ExpensesReport.ReportData): ExpensesExport.Labels {
        val start = period?.start.orEmpty()
        val end = period?.end.orEmpty()
        val periodText = ExpensesChrome.tr("الفترة: {start} إلى {end} (النهاية غير شاملة)", mapOf("start" to start, "end" to end))
        val countTotal = ExpensesChrome.tr(
            "عدد المصروفات: {count} · الإجمالي: {total} جنيه",
            mapOf("count" to data.count.toString(), "total" to ExpensesExport.money(data.total))
        )
        val previous = ExpensesExport.money(data.previousTotal)
        val diff = if (data.previousCount > 0) {
            val delta = ExpensesExport.money(abs(data.total - data.previousTotal))
            if (data.total >= data.previousTotal)
                ExpensesChrome.tr("أعلى من الفترة السابقة بـ {diff} جنيه (السابقة: {prev})", mapOf("diff" to delta, "prev" to previous))
            else
                ExpensesChrome.tr("أقل من الفترة السابقة بـ {diff} جنيه (السابقة: {prev})", mapOf("diff" to delta, "prev" to previous))
        } else ExpensesChrome.tr("مفيش مصروفات مسجلة في الفترة السابقة للمقارنة")
        return ExpensesExport.Labels(
            title = ExpensesChrome.tr("تقرير مصروفاتي"),
            period = periodText,
            countAndTotal = countTotal,
            diff = diff,
            byCategory = ExpensesChrome.tr("حسب الفئة"),
            top = ExpensesChrome.tr("أكبر المصروفات"),
            footer = ExpensesChrome.tr("البيانات من موبايلك بس. التقرير اتجهز على جهازك ومفيش حاجة اترفعت."),
            amountSuffix = ""
        )
    }

    fun shareCsv() {
        if (busy.isNotEmpty()) return
        scope.launch {
            busy = "csv"; error = ""
            val ok = services.exportIo.share(
                ExpensesExport.csvFileName(todayKey),
                ExpensesExport.CSV_MIME,
                ExpensesExport.csvBytes(rows)
            )
            busy = ""
            if (!ok) error = ExpensesChrome.tr("مقدرتش أجهز الملف.")
        }
    }

    fun sharePdf() {
        if (busy.isNotEmpty()) return
        scope.launch {
            busy = "pdf"; error = ""
            val bytes = withContext(Dispatchers.Default) {
                val data = ExpensesReport.expensesReportData(rows, period)
                ExpensesPdf.build(data, labels(data))
            }
            val ok = bytes != null && services.exportIo.share(
                ExpensesExport.pdfFileName(todayKey),
                ExpensesExport.PDF_MIME,
                bytes
            )
            busy = ""
            if (!ok) error = ExpensesChrome.tr("مقدرتش أجهز الملف.")
        }
    }

    RfCard {
        SectionTitle(ExpensesChrome.tr("تصدير المصروفات"))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RfButton(
                text = if (busy == "csv") ExpensesChrome.tr("جاري تجهيز الملف...") else ExpensesChrome.tr("تصدير المصروفات كملف CSV"),
                onClick = { shareCsv() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                enabled = busy.isEmpty()
            )
            RfButtonSecondary(
                text = if (busy == "pdf") ExpensesChrome.tr("جاري تجهيز الملف...") else ExpensesChrome.tr("تقرير المصروفات الشهري PDF"),
                onClick = { sharePdf() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                enabled = busy.isEmpty()
            )
            if (error.isNotEmpty()) Text(error, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.danger)
        }
    }
}
