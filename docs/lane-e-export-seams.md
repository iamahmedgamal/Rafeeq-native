# Lane E — expense export: the two seams I need

Source of truth: `src/components/Expenses.jsx:66-77` (exportCsv, printReport) and `:263-267` (the UI gate).
Both buttons render only when `isPro && rows.length > 0`. Nothing is shown for a non-pro user except the note line.

## 1. Entitlements (pro gate)

```kotlin
// core/Entitlements.kt — foundation owns this file
interface Entitlements {
    /** True once the entitlement has been read at least once. Before that, `pro` means nothing. */
    val resolved: Boolean
    /** True when the subscription grants the pro features. Synchronous, no IO, safe to read during composition. */
    val pro: Boolean
    /** Re-reads the entitlement from wherever the build gets it (Play Billing, a cached token, a flag). */
    suspend fun refresh(): Boolean
}

object NoEntitlements : Entitlements {
    override val resolved: Boolean get() = true
    override val pro: Boolean get() = false
    override suspend fun refresh(): Boolean = false
}

// AppServices(..., val entitlements: Entitlements = NoEntitlements)
```

Behaviour I will implement against it:
- `pro == false` → neither export button is rendered at all (legacy renders nothing, not a disabled button and not a lock badge).
- `pro == false && rows.isNotEmpty()` → the note line only: «تصدير CSV وتقرير PDF شهري متاحين للمشتركين.» or, when the build shows pro naming, «تصدير CSV وتقرير PDF شهري متاحين في رفيق برو.» (legacy picks with `HEALTH_FEATURES`).
- `pro == true && rows.isNotEmpty()` → two buttons, labelled «تصدير المصروفات كملف CSV» and «تقرير المصروفات الشهري PDF», each with « (برو)» appended only when that same flag is on.
- Check unavailable / not yet resolved → treated as `pro == false`. No spinner, no retry, nothing rendered that the user could tap and have fail.
- No flash: the export block is composed only when `resolved == true`, so the CSV button can never paint and then vanish once the check lands. Foundation resolves the entitlement before the expenses card first paints (app start is the natural place); if that is not possible, the block simply stays uncomposed until it is.

I also need the native equivalent of `HEALTH_FEATURES` (a boolean telling the build whether to say «برو»). If it lives in `Flags`, a `Flags.proNaming: Boolean = false` is enough; I only read it for those two labels and the note line.

## 2. File handoff (share / save)

Modelled on the VaultPdfIo pattern foundation already wired:

```kotlin
// core/FileExportIo.kt — foundation owns this file
interface FileExportIo {
    /** True when this device has somewhere to hand the file (share sheet or a document picker). */
    fun available(): Boolean
    /**
     * Writes [bytes] under [fileName] in the app's cache and opens the system share sheet
     * (which is also how a user saves to Files / Drive). Returns true when the sheet opened,
     * false when the write failed or no activity could handle it.
     */
    suspend fun share(fileName: String, mimeType: String, bytes: ByteArray): Boolean
}

object NoFileExportIo : FileExportIo {
    override fun available(): Boolean = false
    override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray): Boolean = false
}

// AppServices(..., val exportIo: FileExportIo = NoFileExportIo)
```

What I do with it:
- CSV: `ExpensesCsv.expensesToCsv(rows)` (already parity-tested) → UTF-8 bytes, `fileName = "rafeeq-expenses-<yyyy-mm-dd>.csv"` (legacy: `rafeeq-expenses-<todayKey>.csv`), `mimeType = "text/csv"`.
- Failure → `error = "مقدرتش أجهز الملف."` (legacy's line), shown in the form's error slot.
- A cancelled share is not an error and shows nothing (legacy ignores `AbortError`).
- `available() == false` → the CSV button is not rendered; the note line stays.

## 3. PDF is more than a seam

Legacy's "PDF report" is `expensesReportHtml(rows, period)` written into a new window and printed by the browser. Native has no browser print, so a PDF has to be rendered. Two options:
- I build the PDF with `android.graphics.pdf.PdfDocument` the way `VaultPdf.kt` does, from `ExpensesReport.expensesReportData(...)`; then it uses the same `FileExportIo.share`.
- Or foundation exposes a generic HTML→PDF printer.

Decided (main, this round): the first option. `PdfDocument` from `ExpensesReport.expensesReportData`, laid out like `VaultPdf.kt`, over the same `FileExportIo.share`. No HTML-to-PDF printer and no WebView anywhere in this path. It is a real report: month header, category totals, the row list, and the same figures the budget panel shows. It needs `ExpensesReport.ReportData` (done, parity-tested) plus a page layout in my package, and it is a real chunk of work, so say which option you want before I start.

## 4. Two things outside this request
- Legacy also renders `DataBackupCard` for pro users in this screen. It is not in my lane today; if it becomes mine, it needs its own file seam.
- `printReport`'s popup-blocked message «المتصفح منع فتح الصفحة…» has no native surface and will not be ported.
