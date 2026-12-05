package eg.rafeeq.app.family

import java.time.LocalDate

/**
 * The family report document, built on the device from one member's own records.
 * Mirrors utils/familyReport.js (2.10.53): the vaccination table and the growth table, nothing else.
 * Two things are added on top of the legacy document because this one leaves the app as a file:
 * the date it was made, and the screen's own record-only line.
 * Nothing here comes from another member, and nothing interprets a value: no normal range, no flag,
 * no advice. Every value is escaped, and dates and numbers keep Latin digits.
 */
object FamilyReport {
    /** Family.jsx:339, verbatim: the screen's record-only line. */
    const val RECORD_ONLY = "القسم ده لتنظيم سجلات وتذكيرات أسرتك بس، مش نصيحة طبية. اسأل دكتورك في أي علاج. بياناتك محفوظة على جهازك."

    const val MIME = "text/html"
    const val FILE_NAME = "rafeeq-family-health.html"

    private const val STYLE = "body{font-family:Arial,sans-serif;padding:24px}table{border-collapse:collapse;width:100%;margin:12px 0}td,th{border:1px solid #cbd5e1;padding:6px 8px;text-align:right;font-size:13px}th{background:#e6f4ef}@media print{button{display:none}}"

    private fun esc(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun cell(value: String): String = "<td>" + esc(value) + "</td>"

    /** Legacy prints an unset measurement as nothing, not as a zero. */
    private fun num(value: Double): String =
        if (value == 0.0) "" else if (value == Math.floor(value) && !value.isInfinite()) value.toLong().toString() else value.toString()

    /**
     * One member's report. [growth] is the whole growth list: the rows of other members are dropped here,
     * so a caller cannot leak a sibling's measurement into this document by passing the wrong list.
     */
    fun document(
        member: FamilyMember,
        growth: List<GrowthEntry>,
        exportedOn: LocalDate,
        stages: List<VaccineStage> = FamilyVaccines.STAGES
    ): String {
        val done = member.vaccines.toSet()
        val rows = stages.flatMap { stage ->
            (stage.mandatory + stage.optional).map { vaccine ->
                val taken = done.contains(vaccine.id)
                val date = if (taken) member.vacMeta[vaccine.id]?.get("date").orEmpty() else ""
                "<tr>" + cell(stage.label) + cell(vaccine.name) + cell(if (taken) "تم" else "لسه") + cell(date) + "</tr>"
            }
        }.joinToString("")
        val growthRows = growth.filter { it.memberId == member.id }.sortedBy { it.date }
            .joinToString("") { entry ->
                "<tr>" + cell(entry.date) + cell(num(entry.w)) + cell(num(entry.h)) + cell(num(entry.head)) + "</tr>"
            }
        val name = esc(member.name)
        val birth = if (member.birthDate.isBlank()) "" else "<p>تاريخ الميلاد: " + esc(member.birthDate) + "</p>"
        return "<!doctype html><html dir=\"rtl\" lang=\"ar\"><head><meta charset=\"utf-8\"/><title>" +
            (if (name.isBlank()) "تقرير" else name) + "</title><style>" + STYLE + "</style></head><body>" +
            "<p>" + esc(RECORD_ONLY) + "</p>" +
            "<h2>" + name + "</h2>" + birth +
            "<p>تاريخ التصدير: " + exportedOn + "</p>" +
            "<h3>التطعيمات</h3><table><tr><th>المرحلة</th><th>التطعيم</th><th>الحالة</th><th>التاريخ</th></tr>" + rows + "</table>" +
            "<h3>النمو</h3><table><tr><th>التاريخ</th><th>الوزن (كجم)</th><th>الطول (سم)</th><th>محيط الرأس (سم)</th></tr>" + growthRows + "</table>" +
            "</body></html>"
    }

    /** The bytes handed to FileExportIo, so the file a caller writes is the document it tested. */
    fun bytes(member: FamilyMember, growth: List<GrowthEntry>, exportedOn: LocalDate): ByteArray =
        document(member, growth, exportedOn).toByteArray(Charsets.UTF_8)
}
