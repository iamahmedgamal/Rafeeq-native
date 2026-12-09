package eg.rafeeq.app.family

/**
 * data/vaccineEvidence.js (2.10.53), carried over word for word.
 *
 * Product-specific regulatory evidence for the optional vaccines: what the Egyptian Drug Authority reports
 * say about each product, and what those reports do not establish. It is not a national optional schedule,
 * a clinic availability feed, or authority to change a child's saved records.
 */
object FamilyVaccineEvidence {

    data class Source(val title: String, val url: String)

    data class Entry(
        val title: String,
        val status: String,
        val summary: String,
        val limit: String,
        val sources: List<Source>
    )

    /** VACCINE_EVIDENCE_CHECKED_AT: the date the sources were last read. */
    const val CHECKED_AT = "2026-11-26"

    /** The disclosure's two fixed lines; the title and the date are the only variables. */
    const val SUMMARY_PREFIX = "المعلومات الطبية والحدود · "
    fun checkedLine(date: String = CHECKED_AT): String =
        "تاريخ قراءة المصادر: $date. تقارير تقييم منتجات، مش جدول قومي للتطعيمات الاختيارية ولا تأكيد سعر أو مخزون."

    private fun eda(title: String, path: String) = Source(title, "https://www.edaegypt.gov.eg/media/$path")

    private fun ext(title: String, url: String) = Source(title, url)

    val ENTRIES: Map<String, Entry> = mapOf(
        "rotavirus" to Entry(
            title = "فيروس الروتا",
            status = "product-resolved",
            summary = "الجدول اتحسم حسب المنتج: تقرير هيئة الدواء لروتاريكس (Rotarix) يذكر كورسًا من جرعتين بفاصل 4 أسابيع على الأقل، فبندا شهرين و4 شهور يكملان هذا المنتج. تقرير روتاتك (RotaTeq) يذكر كورسًا من 3 جرعات يبدأ من 6 إلى 12 أسبوعًا بفواصل من شهر لشهرين، فأضفنا بند الجرعة الثالثة عند 6 شهور معلَّمًا بأنه لروتاتك فقط.",
            limit = "اتأكد من اسم المنتج المكتوب في شهادة طفلك: روتاتك يحتاج الجرعة الثالثة وروتاريكس لا يحتاجها. بداية الكورس ونهايته لهما حدود عمرية في تقارير المنتجين، يراجعها الطبيب لو الجدول اتأخر.",
            sources = listOf(
                eda("هيئة الدواء: Rotarix", "0xrlhubd/par-rotarix_.pdf"),
                eda("هيئة الدواء: RotaTeq", "lpdlc1oy/par_rotateq-5-2026.pdf")
            )
        ),
        "pneumococcal" to Entry(
            title = "المكورات الرئوية",
            status = "schedule-resolved",
            summary = "اتثبت جدول المنتج المعروض: الملخص الرسمي لخصائص Prevenar 13 يصف 3 جرعات أساسية تبدأ من عمر شهرين بفاصل شهر على الأقل بين الجرعات، وجرعة منشطة بين 11 و15 شهرًا. بنود شهرين و4 و6 شهور والمنشطة عند 12 شهرًا مطابقة لهذا الجدول، والـ12 شهرًا داخل نطاق 11-15 شهرًا.",
            limit = "يوجد جدول بديل معتمد من جرعتين أساسيتين ومنشطة (2+1) حسب السياسة المتبعة؛ لو الطبيب اتبعه فبنود التطبيق لا تلزم طفلك. منتجات غير Prevenar 13 قد يختلف جدولها، فثبّت اسم المنتج مع الطبيب.",
            sources = listOf(
                eda("هيئة الدواء: Prevenar 13", "z3bjmgxa/par-prevenar.pdf"),
                ext("الملخص الرسمي لخصائص Prevenar 13 (SmPC)", "https://www.medicines.org.uk/emc/product/453/smpc")
            )
        ),
        "influenza" to Entry(
            title = "الإنفلونزا الموسمية",
            status = "product-age-supported",
            summary = "تقرير هيئة الدواء لمنتج Influvac يذكر استخدامه من عمر 6 شهور. المعلومة تخص المنتج ده، ومش تأكيد لتوفره أو لتركيبة الموسم الحالي.",
            limit = "عدد الجرعات والمنتج المناسب بيتحددوا حسب السن والتطعيمات السابقة وتعليمات الموسم. التطبيق مش بيحسبهم تلقائيًا.",
            sources = listOf(eda("هيئة الدواء: Influvac", "wrkj1zbw/influvac.pdf"))
        ),
        "meningococcal" to Entry(
            title = "الحمى الشوكية المقترن الرباعي",
            status = "age-resolved",
            summary = "اتصحح العمر: تقرير هيئة الدواء لمنتج Nimenrix يذكر استخدامه من عمر 12 شهرًا فأكثر، فالبند اتنقل من 9 شهور إلى 12 شهرًا. ما عندناش مصدر رسمي يدعم سن 9 شهور لهذا اللقاح.",
            limit = "الموضع ده يخص اللقاح الرباعي المقترن (ACWY) المعروض. لو طفلك أخذ الجرعة قبل 12 شهرًا بوصف طبي، سجّلها زي ما حصلت؛ ترتيب التطبيق مش تفسير لحالة فردية.",
            sources = listOf(eda("هيئة الدواء: Nimenrix", "zj1ixkis/par-nimenrix.pdf"))
        ),
        "varicella" to Entry(
            title = "الجديري المائي",
            status = "schedule-resolved",
            summary = "اتحسم الخلاف: تقارير هيئة الدواء لمنتجات VARIVAX وVaricella Vaccine, Live وVarilrix كلها تذكر الاستخدام المعتاد من 12 شهرًا، والنشرة الرسمية لـVarilrix توضح إن 9-11 شهرًا حالات خاصة فقط مش الجدول الروتيني. النشرة نفسها تثبت كورسًا من جرعتين، الثانية بعد 6 أسابيع على الأقل من الأولى ولا يقل الفاصل عن 4 أسابيع أبدًا، فموضع الجرعة الثانية عند 18 شهرًا بعد الأولى عند 12 مطابق.",
            limit = "اختلاف تقرير Varilrix الداخلي (9 شهور في المناقشة الإكلينيكية) ما يغيّرش الاستخدام المعتمد من 12 شهرًا. منتجات أخرى قد تختلف فواصلها؛ الطبيب يراجع نشرة المنتج المستخدم.",
            sources = listOf(
                eda("هيئة الدواء: VARIVAX", "kkgfp3de/par-v210_egyptvarivax_.pdf"),
                eda("هيئة الدواء: Varicella Vaccine, Live", "nevhnjix/par-varicella.pdf"),
                eda("هيئة الدواء: Varilrix", "iazjdnoo/par-varlirix.pdf"),
                ext("النشرة الرسمية لـVarilrix (SmPC)", "https://www.medicines.org.uk/emc/product/1676/smpc")
            )
        ),
        "hepatitisA" to Entry(
            title = "الالتهاب الكبدي (أ)",
            status = "product-schedule-supported",
            summary = "تقرير هيئة الدواء لمنتج Havrix Junior 720 يذكر الاستخدام من عمر سنة، وجرعة منشطة بعد 6 إلى 12 شهرًا من الأولى. ده يدعم إمكان 12 ثم 18 شهرًا لهذا المنتج فقط، مش لكل المنتجات أو أي جرعة أولى متأخرة.",
            limit = "اتأكد من اسم المنتج وتاريخ الجرعة الأولى مع الطبيب. التطبيق ما بيستنتجش ميعاد الجرعة التالية من عنوان العمر، وما بيحددش جرعة شخصية.",
            sources = listOf(eda("هيئة الدواء: Havrix Junior 720", "alafwazd/par-havrix.pdf"))
        )
    )

    /** OPTIONAL_VACCINE_EVIDENCE_KEYS: which evidence entry belongs to which optional vaccine row. */
    val KEYS: Map<String, String> = mapOf(
        "v_r1" to "rotavirus", "v_r2" to "rotavirus", "v_r3" to "rotavirus",
        "v_pc1" to "pneumococcal", "v_pc2" to "pneumococcal", "v_pc3" to "pneumococcal", "v_pcb" to "pneumococcal",
        "v_flu" to "influenza",
        "v_men" to "meningococcal",
        "v_var1" to "varicella", "v_var2" to "varicella",
        "v_ha1" to "hepatitisA", "v_ha2" to "hepatitisA"
    )

    fun forVaccine(id: String): Entry? = ENTRIES[KEYS[id]]
}
