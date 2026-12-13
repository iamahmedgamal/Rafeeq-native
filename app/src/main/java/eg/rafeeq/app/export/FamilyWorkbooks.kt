package eg.rafeeq.app.export

/**
 * The family's spreadsheet, built as bytes on the phone.
 *
 * It carries the household and nothing else: a name, a relation and a recorded birth date, exactly as typed. The
 * medical sections it used to write - medications, the dose log, vaccinations, temperature, growth, labs - are gone
 * with the screens that recorded them, because the owner's rule is that medicine and growth are not part of this
 * app. A workbook that still shipped those sheets would be the same content under a different button.
 *
 * The bytes are the whole deliverable; saving and sharing them is the platform's job, behind FileExportIo.
 */
object FamilyWorkbooks {

    /** The one mime type the workbook is shared with. */
    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    /** The file the family screen writes, and the type a spreadsheet opens. */
    const val HEALTH_FILE_NAME = "rafeeq-family.xlsx"
    const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    /** siteOrigin.js default. The one place the public origin is set. */
    const val SITE_ORIGIN = "https://rafeeq-eg.pages.dev"

    /**
     * The household, member by member, as the person entered it. Two sheets: what the file is, and who is in it.
     * Nothing is computed and nothing medical is written.
     */
    fun health(members: List<FamilyMemberRow> = emptyList()): ByteArray {
        val about = Xlsx.Sheet(
            name = "عن الملف",
            rows = listOf(
                listOf("رفيق | أفراد الأسرة"),
                listOf("قائمة أفراد الأسرة بأسمائهم وصفاتهم وتواريخ ميلادهم كما أدخلها المستخدم، من غير أي بيانات صحية."),
                listOf("الملف لا يحتوي أدوية ولا تطعيمات ولا حرارة ولا نمو ولا تحاليل، ومفيش فيه أي نصيحة طبية."),
                listOf(SITE_ORIGIN + "/")
            ),
            widths = listOf(115),
            styles = mapOf(0 to 2),
            heights = mapOf(0 to 30, 1 to 42, 2 to 42, 3 to 26)
        )
        val people = table(
            "أفراد الأسرة",
            listOf("الاسم", "الصفة في الأسرة", "تاريخ الميلاد المسجل", "المعرّف المحلي"),
            members.map { listOf(it.name, it.relation, it.birthDate, it.id) },
            listOf(28, 22, 24, 28)
        )
        return Xlsx.build(listOf(about, people))
    }

    private fun table(name: String, head: List<String>, rows: List<List<String>>, widths: List<Int>): Xlsx.Sheet {
        val all = mutableListOf(head)
        all += rows
        val heights = mutableMapOf(0 to 26)
        return Xlsx.Sheet(name = name, rows = all, widths = widths, styles = mapOf(0 to 1), heights = heights)
    }

    /** A household member as the sheet needs it: the three facts the owner kept, and the local id. */
    data class FamilyMemberRow(
        val id: String,
        val name: String = "",
        val relation: String = "",
        val birthDate: String = "",
    )
}
