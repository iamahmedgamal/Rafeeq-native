package eg.rafeeq.app.family

/**
 * The vaccination stages, generated from src/data/family.js (2.10.53) by
 * node native/parity/family/gen-vaccines.js. Do not edit by hand: regenerate, and the parity test
 * compares this list against app/src/test/resources/family/vaccines.json.
 */
object FamilyVaccines {
    val STAGES: List<VaccineStage> = listOf(
        VaccineStage("birth", 0, "عند الولادة (أول 24 ساعة - أسبوعين)", mandatory = listOf(VaccineRow("v_hbv0", "الالتهاب الكبدي الفيروسي (B) الجرعة الصفرية", "حقن بالعضل - أول 24 ساعة", ""), VaccineRow("v_opv0", "شلل الأطفال الفموي (الجرعة الصفرية)", "نقطتان بالفم", ""), VaccineRow("v_bcg", "الدرن (BCG)", "حقن بالجلد - الكتف الأيسر", "")), optional = listOf()),
        VaccineStage("2m", 2, "عمر شهرين", mandatory = listOf(VaccineRow("v_p1", "التطعيم الخماسي (الجرعة الأولى)", "حقن بالعضل - الفخذ الأيمن", ""), VaccineRow("v_o1", "شلل الأطفال الفموي (الجرعة الأولى)", "نقطتان بالفم", ""), VaccineRow("v_i1", "شلل الأطفال بالحقن (سولك IPV)", "حقن بالعضل - الفخذ الأيسر", "")), optional = listOf(VaccineRow("v_r1", "لقاح فيروس الروتا - الجرعة الأولى", "", "المصل واللقاح (VACSERA)"), VaccineRow("v_pc1", "لقاح المكورات الرئوية - الجرعة الأولى", "", "المصل واللقاح (VACSERA)"))),
        VaccineStage("4m", 4, "عمر 4 شهور", mandatory = listOf(VaccineRow("v_p2", "التطعيم الخماسي (الجرعة الثانية)", "حقن بالعضل - الفخذ الأيمن", ""), VaccineRow("v_o2", "شلل الأطفال الفموي (الجرعة الثانية)", "نقطتان بالفم", ""), VaccineRow("v_i2", "شلل الأطفال بالحقن (IPV - الجرعة الثانية)", "حقن بالعضل - الفخذ الأيسر", "")), optional = listOf(VaccineRow("v_r2", "لقاح فيروس الروتا - الجرعة الثانية", "", "المصل واللقاح (VACSERA)"), VaccineRow("v_pc2", "لقاح المكورات الرئوية - الجرعة الثانية", "", "المصل واللقاح (VACSERA)"))),
        VaccineStage("6m", 6, "عمر 6 شهور", mandatory = listOf(VaccineRow("v_p3", "التطعيم الخماسي (الجرعة الثالثة)", "حقن بالعضل - الفخذ الأيمن", ""), VaccineRow("v_o3", "شلل الأطفال الفموي (الجرعة الثالثة)", "نقطتان بالفم", ""), VaccineRow("v_i3", "شلل الأطفال بالحقن (IPV - الجرعة الثالثة)", "حقن بالعضل - الفخذ الأيسر", ""), VaccineRow("v_va6", "كبسولة فيتامين (أ) 100 ألف وحدة (مكمّل غذائي مش تطعيم)", "بالفم - الجدول الرسمي ولوحة مركز بيتفقوا على 100 ألف عند 6 شهور", "", supplement = true)), optional = listOf(VaccineRow("v_pc3", "لقاح المكورات الرئوية - الجرعة الثالثة", "", "المصل واللقاح (VACSERA)"), VaccineRow("v_r3", "لقاح فيروس الروتا - الجرعة الثالثة (روتاتك فقط)", "", "المصل واللقاح (VACSERA)"), VaccineRow("v_flu", "لقاح الإنفلونزا الموسمية", "", "المصل واللقاح (VACSERA)"))),
        VaccineStage("9m", 9, "عمر 9 شهور", mandatory = listOf(VaccineRow("v_o4", "شلل الأطفال الفموي (الجرعة الرابعة)", "نقطتان بالفم", "")), optional = listOf()),
        VaccineStage("12m", 12, "عمر سنة (12 شهراً)", mandatory = listOf(VaccineRow("v_mmr1", "الثلاثي الفيروسي (MMR - الجرعة الأولى)", "تحت الجلد - الذراع الأيمن", ""), VaccineRow("v_o5", "شلل الأطفال الفموي (الجرعة الخامسة)", "نقطتان بالفم", ""), VaccineRow("v_va12", "فيتامين (أ) (مكمّل غذائي مش تطعيم)", "بالفم - الجرعة مختلفة بين المصادر: الدليل الرسمي 100 ألف، ولوحة مركز 200 ألف (كبسولتين 100 أو كبسولة 200). اسأل مركزك", "", supplement = true)), optional = listOf(VaccineRow("v_var1", "لقاح الجديري المائي - الجرعة الأولى", "", "المصل واللقاح (VACSERA)"), VaccineRow("v_ha1", "لقاح الالتهاب الكبدي (أ) - الجرعة الأولى", "", "المصل واللقاح (VACSERA)"), VaccineRow("v_pcb", "المنشطة للمكورات الرئوية", "", "المصل واللقاح (VACSERA)"), VaccineRow("v_men", "لقاح الحمى الشوكية المقترن الرباعي", "", "المصل واللقاح (VACSERA)"))),
        VaccineStage("18m", 18, "عمر سنة ونصف (18 شهراً)", mandatory = listOf(VaccineRow("v_dtp", "المنشطة للثلاثي البكتيري (DTP)", "حقن بالعضل - الفخذ الأيسر", ""), VaccineRow("v_mmr2", "الثلاثي الفيروسي (MMR - الجرعة الثانية)", "تحت الجلد - الذراع الأيمن", ""), VaccineRow("v_opvb18", "شلل الأطفال الفموي (الجرعة المنشطة)", "نقطتان بالفم", ""), VaccineRow("v_va18", "فيتامين (أ) 200 ألف وحدة (مكمّل غذائي مش تطعيم)", "بالفم - كبسولة 200 ألف أو كبسولتين 100 ألف حسب مركزك، وبعدها كل 6 شهور لحد 5 سنين", "", supplement = true)), optional = listOf(VaccineRow("v_ha2", "لقاح الالتهاب الكبدي (أ) - الجرعة الثانية", "", "المصل واللقاح (VACSERA)"), VaccineRow("v_var2", "لقاح الجديري المائي - الجرعة الثانية", "", "المصل واللقاح (VACSERA)")))
    )

    fun stageOf(id: String): VaccineStage? = STAGES.firstOrNull { it.stage == id }

    /**
     * data/family.js:87-90. Records whose classification changed, kept so an imported profile can see what
     * it used to hold and tick the corrected items itself. These ids are not in STAGES on purpose.
     */
    data class LegacyRecord(val id: String, val name: String, val age: String, val note: String)

    val LEGACY_RECORDS = listOf(
        LegacyRecord(
            "v_va1", "كبسولة فيتامين (أ) المركزة", "عمر 9 شهور",
            "كان مسجلًا هنا عند 9 شهور. الجدول الرسمي وجدول المركز ما فيهوش فيتامين أ عند 9 شهور."
        ),
        LegacyRecord(
            "v_ob", "شلل الأطفال المنشطة + كبسولتا فيتامين (أ)", "عمر سنة ونصف (18 شهراً)",
            "كان بند واحد مجمّع. اتقسم دلوقتي لبندين: الشلل المنشط، وفيتامين أ. التطبيق مش بيفترض إن مكوّن منهم اتاخد."
        )
    )

    /** Family.jsx:440: the old records this member still carries. */
    fun legacyRecordsFor(vaccines: List<String>): List<LegacyRecord> = LEGACY_RECORDS.filter { vaccines.contains(it.id) }

    /** Family.jsx:477: an optional row hides the dose number from its name. */
    private val DOSE_SUFFIX = Regex("\\s*-\\s*الجرعة (الأولى|الثانية|الثالثة)")

    fun displayName(name: String): String = name.replace(DOSE_SUFFIX, "")

    /** Family.jsx:433: which lists the tab shows. */
    const val FILTER_ALL = "all"
    const val FILTER_MANDATORY = "mandatory"
    const val FILTER_OPTIONAL = "optional"

}
