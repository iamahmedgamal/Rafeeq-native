package eg.rafeeq.app.export

/**
 * utils/xlsx.js 2.10.53: the family's two spreadsheets, built as bytes on the phone.
 *
 * Both are the member's own recorded data, exactly as typed, plus the record-only line. No advice, no normal
 * range, no computed future dose. The bytes are the whole deliverable; saving and sharing them is the
 * platform's job, behind FileExportIo.
 */
object FamilyWorkbooks {

    /** The one mime type the two workbooks are shared with. */
    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"


    /** utils/xlsx.js: the two files the family screen writes, and the type a spreadsheet opens. */
    const val MEDS_FILE_NAME = "rafeeq-medications.xlsx"
    // Not «health»: the workbook carries a name, a relation and a birth date, and nothing medical, so the file
    // the person sees must not claim otherwise.
    const val HEALTH_FILE_NAME = "rafeeq-family.xlsx"
    const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    /** siteOrigin.js default. The one place the public origin is set. */
    const val SITE_ORIGIN = "https://rafeeq-eg.pages.dev"

    /** Date.parse then toISOString: UTC, minute precision, or empty when the value is not a time. */
    fun utcMinute(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        return runCatching {
            java.time.Instant.parse(iso.trim()).atOffset(java.time.ZoneOffset.UTC)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        }.getOrElse {
            runCatching {
                java.time.OffsetDateTime.parse(iso.trim()).atZoneSameInstant(java.time.ZoneOffset.UTC)
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            }.getOrDefault("")
        }
    }

    fun status(ongoing: Boolean, stopped: Boolean): String =
        listOf(if (ongoing) "مستمر" else "", if (stopped) "اتوقف" else "").filter { it.isNotEmpty() }.joinToString(" / ")

    /**
     * The medications of one person. [memberName] is the name as recorded; a blank name prints as legacy's
     * blank. [meds] are already the selected person's own rows.
     */
    fun medications(
        memberName: String,
        meds: List<MedRow>,
        url: String = SITE_ORIGIN
    ): ByteArray {
        val head = listOf(
            "الدواء", "الجرعة (زي ما اتكتبت)", "كل كام ساعة", "عدد الأيام", "إجمالي الجرعات",
            "الجرعات المسجلة", "الحالة", "الطبيب", "التشخيص", "بداية الدواء (UTC)"
        )
        val rows = mutableListOf<List<String>>()
        rows += listOf("رفيق | جدول أدوية " + memberName)
        rows += listOf("بيانات أدخلها المستخدم في تطبيق رفيق زي ما هي، من غير أي نصيحة طبية. $url")
        rows += listOf(emptyList<String>())
        rows += head
        for (med in meds) {
            rows += listOf(
                med.name, med.dose, med.hrs.toString(), med.days.toString(), med.total.toString(),
                med.taken.toString(), status(med.ongoing, med.stopped), med.doctor, med.diagnosis, utcMinute(med.startAt)
            )
        }
        val doses = mutableListOf<List<String>>()
        doses += listOf("الدواء", "وقت تسجيل الجرعة (UTC)")
        for (med in meds) for (at in med.doseHistory) doses += listOf(med.name, utcMinute(at))
        return Xlsx.build(
            listOf(
                Xlsx.Sheet(
                    name = "الأدوية",
                    rows = rows,
                    widths = listOf(26, 24, 11, 10, 12, 12, 14, 18, 24, 20),
                    styles = mapOf(0 to 2, 1 to 4, 2 to 0, 3 to 1),
                    heights = mapOf(0 to 26, 1 to 32, 3 to 30),
                    merges = listOf("A1:J1", "A2:J2")
                ),
                Xlsx.Sheet(
                    name = "سجل الجرعات",
                    rows = doses,
                    widths = listOf(28, 28),
                    styles = mapOf(0 to 1),
                    heights = mapOf(0 to 24)
                )
            )
        )
    }

    /** One medication as the sheet needs it. The model's field names differ; this is the sheet's shape. */
    data class MedRow(
        val memberId: String = "",
        val name: String = "",
        val dose: String = "",
        val hrs: Int = 0,
        val days: Int = 0,
        val total: Int = 0,
        val taken: Int = 0,
        val ongoing: Boolean = false,
        val stopped: Boolean = false,
        val doctor: String = "",
        val diagnosis: String = "",
        val startAt: String? = null,
        val doseHistory: List<String> = emptyList()
    )

    /** A number the way the browser's String() printed it: 70.0 is "70", 9.5 stays "9.5". */
    fun num(value: Double): String =
        if (value.isFinite() && value == Math.floor(value) && Math.abs(value) < 1e15) value.toLong().toString() else value.toString()

    /** One table sheet: a header row plus the rows, with a height per row computed from its longest cell. */
    private fun table(name: String, head: List<String>, rows: List<List<String>>, widths: List<Int>): Xlsx.Sheet {
        val all = listOf(head) + rows
        val heights = all.mapIndexed { i, row ->
            val needed = row.mapIndexed { c, value ->
                val width = widths.getOrNull(c) ?: 20
                val per = Math.max(8, width - 3)
                ((value.length + per - 1) / per + 1) * 15
            }
            i to (if (i == 0) 32 else minOf(180, maxOf(28, needed.maxOrNull() ?: 28)))
        }.toMap()
        return Xlsx.Sheet(name = name, rows = all, widths = widths, styles = mapOf(0 to 1), heights = heights)
    }

    /**
     * The family health record: eight sheets of the member's own data as entered. Never advice, never a computed
     * future dose, never a normal range. A lab attachment is named as not included, because the bytes stay on the
     * phone.
     */
    fun health(
        members: List<FamilyMemberRow> = emptyList(),
        medications: List<MedRow> = emptyList(),
        temperature: List<TemperatureRow> = emptyList(),
        growth: List<GrowthRow> = emptyList(),
        labs: List<LabRow> = emptyList(),
        vaccineLabels: Map<String, String> = emptyMap()
    ): ByteArray {
        val byId = members.associate { it.id to it.name }
        fun person(id: String): String =
            (byId[id] ?: "فرد غير موجود في القائمة") + " (" + id.ifEmpty { "بدون معرّف" } + ")"

        val about = Xlsx.Sheet(
            name = "عن الملف",
            rows = listOf(
                listOf("رفيق | سجل صحة الأسرة"),
                listOf("نسخة مقروءة من بيانات أدخلها المستخدم كما هي، وليست نصيحة طبية أو نسخة احتياطية قابلة للاسترجاع."),
                listOf("الملف يحتوي على بيانات صحية حساسة وغير مشفّرة. احفظه في مكان آمن ولا تشاركه إلا باختيارك."),
                listOf("أوقات تسجيل الجرعات والحرارة وبداية الدواء مكتوبة بتوقيت UTC. تواريخ اليوم فقط محفوظة كما سُجلت."),
                listOf("صور مرفقات التحاليل غير مضمّنة. احتفظ بأصل المرفقات على جهازك. لا يحتوي الملف على مواعيد جرعات مستقبلية محسوبة."),
                listOf("التطعيمات هنا سجل اختيارات المستخدم فقط. لا يُعد الملف تأكيدًا طبيًا بتلقي أي تطعيم أو توصية بجرعة."),
                listOf(SITE_ORIGIN + "/")
            ),
            widths = listOf(115),
            styles = mapOf(0 to 2),
            heights = mapOf(0 to 30, 1 to 42, 2 to 42, 3 to 42, 4 to 48, 5 to 42, 6 to 26)
        )

        val people = table(
            "أفراد الأسرة",
            listOf("الاسم", "الصفة في الأسرة", "تاريخ الميلاد المسجل", "المعرّف المحلي"),
            members.map { listOf(it.name, it.relation, it.birthDate, it.id) },
            listOf(28, 22, 24, 28)
        )
        val meds = table(
            "الأدوية",
            listOf("الفرد (المعرّف)", "الدواء", "الجرعة كما سُجلت", "كل كام ساعة", "عدد الأيام", "إجمالي الجرعات المسجل", "الجرعات المسجلة", "الحالة", "الطبيب", "التشخيص", "بداية الدواء (UTC)"),
            medications.map {
                listOf(person(it.memberId), it.name, it.dose, it.hrs.toString(), it.days.toString(), it.total.toString(),
                    it.taken.toString(), status(it.ongoing, it.stopped), it.doctor, it.diagnosis, utcMinute(it.startAt))
            },
            listOf(25, 24, 24, 14, 13, 16, 16, 16, 22, 26, 22)
        )
        val doses = table(
            "سجل الجرعات",
            listOf("الفرد (المعرّف)", "الدواء", "وقت تسجيل الجرعة (UTC)"),
            medications.flatMap { med -> med.doseHistory.map { listOf(person(med.memberId), med.name, utcMinute(it)) } },
            listOf(30, 30, 30)
        )
        val vaccines = table(
            "التطعيمات المسجلة",
            listOf("الفرد (المعرّف)", "اسم التطعيم أو معرّفه", "المعرّف", "التاريخ المسجل", "الملاحظة المسجلة"),
            members.flatMap { member ->
                member.vaccines.map { id ->
                    val meta = member.vacMeta[id].orEmpty()
                    listOf(person(member.id), vaccineLabels[id] ?: id, id, meta["date"] ?: "", meta["note"] ?: "")
                }
            },
            listOf(28, 48, 24, 22, 40)
        )
        val fevers = table(
            "الحرارة",
            listOf("الفرد (المعرّف)", "درجة الحرارة (°C)", "وقت التسجيل (UTC)", "ملاحظات", "وقت التذكير المسجل (UTC)"),
            temperature.map { listOf(person(it.memberId), it.temp, utcMinute(it.at), it.note, utcMinute(it.remindAt)) },
            listOf(28, 22, 26, 42, 28)
        )
        val grown = table(
            "النمو",
            listOf("الفرد (المعرّف)", "التاريخ", "الوزن (كجم)", "الطول (سم)", "محيط الرأس كما سُجل"),
            growth.map { listOf(person(it.memberId), it.date, num(it.w), num(it.h), num(it.head)) },
            listOf(28, 22, 20, 20, 26)
        )
        val labRows = table(
            "التحاليل",
            listOf("الفرد (المعرّف)", "التحليل", "النتيجة كما سُجلت", "الحد الأدنى كما سُجل", "الحد الأعلى كما سُجل", "التاريخ", "المعمل", "ملاحظات", "مرفق على الجهاز"),
            labs.map {
                listOf(person(it.memberId), it.name, it.value, it.min, it.max, it.date, it.center, it.note,
                    if (it.photo.isNotEmpty()) "نعم، غير مضمّن في الملف" else "لا")
            },
            listOf(28, 24, 25, 22, 22, 20, 26, 36, 28)
        )
        return Xlsx.build(listOf(about, people, meds, doses, vaccines, fevers, grown, labRows))
    }

    /** A household member as the sheet needs it. */
    data class FamilyMemberRow(
        val id: String,
        val name: String = "",
        val relation: String = "",
        val birthDate: String = "",
        val vaccines: List<String> = emptyList(),
        val vacMeta: Map<String, Map<String, String>> = emptyMap()
    )

    data class TemperatureRow(
        val memberId: String,
        val temp: String = "",
        val at: String = "",
        val note: String = "",
        val remindAt: String? = null
    )

    data class GrowthRow(
        val memberId: String,
        val date: String = "",
        val w: Double = 0.0,
        val h: Double = 0.0,
        val head: Double = 0.0
    )

    data class LabRow(
        val memberId: String,
        val name: String = "",
        val value: String = "",
        val min: String = "",
        val max: String = "",
        val date: String = "",
        val center: String = "",
        val note: String = "",
        val photo: String = ""
    )
}
