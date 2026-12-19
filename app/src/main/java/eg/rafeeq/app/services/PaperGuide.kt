package eg.rafeeq.app.services

/**
 * One paper, three answers — where it comes from, how it is issued, and what it costs (19 Dec 2026).
 *
 * A paper row on the service page used to be a tick box and nothing else: how a paper is obtained was only
 * reachable through «محتاج ورق تاني الأول؟», and only for the papers that fold happened to list. This file holds
 * the answers as data, so the checklist row, the gathered «قائمة الأوراق» screen and the paper page itself read
 * one table instead of three. Nothing here writes a fact of its own: the issuing record is a service in the same
 * catalogue (a national ID card, a birth certificate, a criminal record…), and every line the page shows is read
 * out of that record. Where the record publishes nothing, the page says so — it never fills the gap with a guess.
 *
 * Pure Kotlin on purpose: no Android, no Compose, so the rules can be compiled and run on their own
 * (tools/paper-guide-check.sh) and proven against the web's utils/paperGuide.js case for case.
 */
data class PaperFee(val label: String, val price: String?, val state: String)

/** The issuing service, as the paper page needs it. Built from a catalogue row by [of]. */
data class PaperIssuer(
    val id: String,
    val name: String,
    val office: String,
    val online: String,
    val steps: List<String>,
    val fees: List<PaperFee>,
)

/**
 * What the page can say, and what it has to admit it does not have. The three gaps are separate on purpose: an
 * issuing record can publish its office and its steps and still publish no fee, and one collapsed sentence would
 * hide the part it does know.
 */
data class PaperFacts(
    val where: String,
    val online: String,
    val steps: List<String>,
    val fees: List<PaperFee>,
    val gapWhere: Boolean,
    val gapHow: Boolean,
    val gapFee: Boolean,
)

/** One rule of the classification table: what the sentence is about, and the wording that disqualifies it. */
data class PaperRule(val kind: String, val serviceId: String? = null, val match: Regex, val not: Regex? = null)

/** An issuing body, as its own published page describes it. */
data class PaperAuthority(
    val match: List<Regex>,
    val name: String,
    val where: String = "",
    val how: String = "",
    val fee: String? = null,
    val url: String,
    val readAt: String,
)

/** A paper somebody searched for and did not find published: the date and the reason are part of the answer. */
data class PaperLooked(val match: List<Regex>, val checkedAt: String, val reason: String)

/**
 * What a paper is, before anything else: only an issued document has an issuing authority. A photocopy points at
 * the original, a form or a photo is prepared by the applicant, a field is not a paper, and a note is a sentence
 * about the service rather than something to bring.
 */
data class PaperKind(
    val kind: String,
    val serviceId: String?,
    val authority: PaperAuthority?,
    val looked: PaperLooked?,
)

object PaperGuide {
    // ---- The rule table, ported from the web table on 19 Dec 2026 --------------------------------------
    //
    // The first native table was thirteen substrings, and a substring is not a subject: «صورة بطاقة التموين»
    // contains «بطاقة», so a ration-card photocopy opened the national ID page, and «وثيقة تأمين المركبة»
    // contains «تأمين», so a car-insurance policy opened the social-insurance page. Each rule below states the
    // paper as the subject of the sentence, may carry the wording that disqualifies it, and the order is the
    // web table's order — the first rule that matches wins.
    val COPY_PREFIX = Regex("^\\s*صورة(?:\\s|\$)|صورة من |صورة ضوئية|صورة كاملة من كل صفحاته")

    val RULES: List<PaperRule> = listOf(
        PaperRule(kind = "issued", serviceId = "birth-cert", match = Regex("^\\s*(?:أصل |صورة )?شهادة (?:الميلاد|ميلاد)")),
        PaperRule(kind = "issued", serviceId = "id-card", match = Regex("^\\s*(?:أصل |صورة )?(?:بطاقة (?:الرقم القومي|تحقيق الشخصية|شخصية|عائلية)|بطاقة رقم قومي)"), not = Regex("تموين")),
        PaperRule(kind = "issued", serviceId = "passport", match = Regex("^\\s*(?:أصل |صورة )?جواز سفر"), not = Regex("صورة كاملة من كل صفحاته")),
        PaperRule(kind = "issued", serviceId = "criminal-record", match = Regex("(?:^|\\s)(?:فيش|صحيفة الحالة الجنائية)")),
        PaperRule(kind = "issued", serviceId = "military-cert", match = Regex("^\\s*(?:أصل |صورة )?(?:شهادة (?:الجيش|التجنيد|الموقف من التجنيد)|موقف التجنيد|مستند التجنيد)")),
        PaperRule(kind = "issued", serviceId = "family-record", match = Regex("^\\s*(?:أصل |صورة )?(?:قيد عائلي|قيد الأسرة|مستخرج قيد عائلي)")),
        PaperRule(kind = "issued", serviceId = "marriage-doc", match = Regex("^\\s*(?:أصل |صورة )?(?:قسيمة زواج|وثيقة الزواج)")),
        PaperRule(kind = "issued", serviceId = "death-cert", match = Regex("^\\s*(?:أصل |صورة )?(?:شهادة وفاة|قسيمة وفاة)")),
        PaperRule(kind = "issued", serviceId = "travel-movements-cert", match = Regex("^\\s*(?:أصل |صورة )?شهادة تحركات")),
        PaperRule(kind = "issued", serviceId = "ration-card", match = Regex("^\\s*(?:أصل |صورة )?بطاقة التموين")),
        PaperRule(kind = "issued", serviceId = "social-insurance-print", match = Regex("^\\s*(?:أصل |صورة )?(?:برنت|بيان حالة تأمينية|شهادة تأمينية|برنت التأمينات|خطاب من التأمينات)")),
        PaperRule(kind = "issued", serviceId = "commercial-reg", match = Regex("^\\s*(?:أصل |صورة )?(?:السجل التجاري|سجل تجاري|مستخرج السجل التجاري)")),
        PaperRule(kind = "issued", serviceId = "driving", match = Regex("^\\s*(?:أصل |صورة )?رخصة (?:القيادة|قيادة)")),
        PaperRule(kind = "issued", serviceId = "integrated-card", match = Regex("بطاقة الخدمات المتكاملة")),
        PaperRule(kind = "issued", serviceId = "military-cert", match = Regex("الموقف من التجنيد")),
        PaperRule(kind = "issued", serviceId = "id-card", match = Regex("بطاق[ةه] رقم قوم[يى]"), not = Regex("تموين")),
        PaperRule(kind = "issued", serviceId = "tax-card", match = Regex("البطاق[ةه] الضريبي[ةه]")),
        PaperRule(kind = "issued", serviceId = "notary", match = Regex("^\\s*(?:توكيل|التوكيلات|سند الصفة في التوكيل)")),
        PaperRule(kind = "issued", serviceId = "work-stub", match = Regex("^\\s*كعب العمل")),
        PaperRule(kind = "issued", serviceId = "car-license-renewal", match = Regex("^\\s*(?:أصل |صورة )?(?:رخصة تسيير|تجديد رخصة (?:المركبة|السيارة)|رخصة السيارة)"), not = Regex("لأول مرة")),
        PaperRule(kind = "issued", serviceId = "vehicle-license-lost", match = Regex("^\\s*(?:أصل |صورة )?(?:بدل فاقد أو تالف رخصة)")),
        PaperRule(kind = "issued", serviceId = "vehicle-data-certificate", match = Regex("^\\s*(?:أصل |صورة )?شهادة بيانات (?:مركبة|سيارة)")),
        PaperRule(kind = "issued", serviceId = "cairo-giza-traffic-units", match = Regex("^\\s*(?:بدل (?:فاقد|تالف) )?ملصق إلكتروني")),
        PaperRule(kind = "issued", serviceId = "smart-electricity-meter", match = Regex("^\\s*عداد (?:كهرباء|كودي|ذكي)")),
        PaperRule(kind = "issued", serviceId = "water-meter-install", match = Regex("^\\s*عداد مياه")),
        PaperRule(kind = "issued", serviceId = "driving-renew", match = Regex("^\\s*(?:أصل |صورة )?تجديد رخصة (?:القيادة|قيادة)")),
        PaperRule(kind = "issued", serviceId = "lost-driving-license", match = Regex("^\\s*(?:أصل |صورة )?بدل (?:فاقد|تالف) (?:أو (?:بدل )?(?:فاقد|تالف) )?رخصة (?:القيادة|قيادة)")),
        PaperRule(kind = "issued", serviceId = "vehicle-first-license", match = Regex("^\\s*(?:أصل |صورة )?رخصة (?:تسيير )?مركبة لأول مرة|^\\s*(?:أصل |صورة )?ترخيص (?:سيارة|مركبة) جديدة")),
        PaperRule(kind = "issued", serviceId = "vehicle-ownership-transfer", match = Regex("نقل (?:قيد|ملكية) (?:مركبة|سيارة)")),
        PaperRule(kind = "issued", serviceId = "vehicle-first-license", match = Regex("نموذج (?:251|253|101)|الفحص البيئي")),
        PaperRule(kind = "copy", match = Regex("(?:^|\\s)صورة (?:من |ضوئية )?(?:أصل )?")),
        PaperRule(kind = "copy", match = Regex("^\\s*أصل [^،]+ (?:مع|و) ?صورة")),
        PaperRule(kind = "self", match = Regex("(?:^|\\s)(?:\\d+ )?صور(?:ة)? (?:شمسية|ملونة|فوتوغرافية)|4×6|4x6")),
        PaperRule(kind = "self", match = Regex("^\\s*(?:استمارة|نموذج)")),
        PaperRule(kind = "data", match = Regex("^\\s*(?:بيانات|ادخال|إدخال|الرقم القومي|اسم |اكتب|بصمات|للاستعلام|رقم قومي|تُدخل بيانات)")),
        PaperRule(kind = "note", match = Regex("^\\s*(?:لم نثبت|دي قائمة|الصفحة|لا يوجد|قائمة المستندات|الاتنين|بصفة|مسار|المستخرج|في الحالتين|أن يكون|للفاقد|حدد|مش محتاج|الاستمارة|مرفقات|البيانات|الطلب|قيد الأفراد|التظلم|سداد|البيع|لو مقدم|القيد والتجديد|ما يفيد|المستندات|لا نعمم|أي مستند|الرسوم|الخدمة|بيتطلب|بيتحدد|الشروط|خطوات|إجراء|بعد|قبل|المدخلات المطلوبة|صفحة المصلحة|قسم المستندات في صفحة|الصفحات لا تعرض|مفيش مستندات|لا تعني عبارة|الكتالوج المنشور|خبر الماكينات|للصفحات الثلاث|استعلام رخص)")),
        PaperRule(kind = "data", match = Regex("^\\s*(?:اسم|رقم|الاسم|تاريخ|موقف|كود)\\s")),
    )

    // What each service's own page says the paper costs, in the channel it says it for (19 Dec 2026).
    //
    // A fee is not one number: the civil registry counter and the ministry's online portal price the same paper
    // differently, and the criminal record prints the fee and the martyr stamp as two lines on purpose, so a
    // table that added them would publish a figure no page publishes. A service the authority prices nowhere
    // keeps an empty list, which is an answer: the page then says «مفيش رسم منشور».
    val FEES: Map<String, List<PaperFee>> = mapOf(
        "id-card" to listOf(
            PaperFee("مكتب السجل المدني — الرقم القومي — الاستمارة العادية", "50 ج.م", ""),
            PaperFee("مكتب السجل المدني — الرقم القومي — العاجلة", "125 ج.م", ""),
            PaperFee("مكتب السجل المدني — الرقم القومي — الخاصة", "175 ج.م", ""),
            PaperFee("أونلاين (بوابة الوزارة) — استمارة رقم قومي عادية", "50 ج.م", ""),
            PaperFee("أونلاين (بوابة الوزارة) — استمارة رقم قومي مستعجلة", "125 ج.م", ""),
            PaperFee("أونلاين (بوابة الوزارة) — استمارة رقم قومي فورية", "175 ج.م", ""),
            PaperFee("مكتب السجل المدني — الرقم القومي — عاجل في نفس اليوم", "305 ج.م", ""),
        ),
        "id-lost" to listOf(
            PaperFee("أونلاين (بوابة الوزارة) — بطاقة رقم قومي (بدل فاقد/تالف)", "175 ج.م", ""),
        ),
        "birth-cert" to listOf(
            PaperFee("مكتب السجل المدني — شهادة الميلاد المميكنة — أول مرة", "45 ج.م", ""),
            PaperFee("مكتب السجل المدني — شهادة الميلاد المميكنة — تاني مرة", "25 ج.م", ""),
            PaperFee("أونلاين (بوابة الوزارة) — شهادة ميلاد مميكنة أول مرة", "80 ج.م", ""),
            PaperFee("أونلاين (بوابة الوزارة) — شهادة ميلاد مميكنة (تاني مرة)", "65 ج.م", ""),
        ),
        "death-cert" to listOf(
            PaperFee("أونلاين (بوابة الوزارة) — شهادة وفاة مميكنة", "65 ج.م", ""),
            PaperFee("مكتب الصحة (تبليغ/قيد) — قيد الوفاة", "25 ج.م", ""),
        ),
        "marriage-doc" to listOf(
            PaperFee("أونلاين (بوابة الوزارة) — وثيقة زواج مميكنة", "70 ج.م", ""),
            PaperFee("مكتب الصحة (قيد) — قيد الزواج أو الطلاق", "40 ج.م", ""),
        ),
        "family-record" to listOf(
            PaperFee("مكتب السجل المدني — القيد العائلي", "25 ج.م", ""),
            PaperFee("أونلاين (بوابة الوزارة) — قيد عائلي مميكن تاني مرة", "65 ج.م", ""),
            PaperFee("أونلاين (بوابة الوزارة) — قيد فردي مميكن", "65 ج.م", ""),
        ),
        "address-change" to emptyList(), // the authority publishes no tariff for this service
        "passport" to listOf(
            PaperFee("مكتب الجوازات — رسم إصدار جواز السفر المميكن", "705 ج.م", ""),
            PaperFee("مكتب الجوازات — بدل فاقد أو تالف", "1155 ج.م", ""),
            PaperFee("خدمة جواز السفر المميز (استخراج واستلام نفس اليوم) — قيمة الخدمة المميزة", "500 ج.م", ""),
            PaperFee("خدمة جواز السفر العاجل (استلام يوم العمل التالي) — قيمة الخدمة العاجلة", "100 ج.م", ""),
        ),
        "passport-renew" to listOf(
            PaperFee("مكتب الجوازات — رسم إصدار الجواز المميكن عند التجديد", "705 ج.م", ""),
            PaperFee("خدمة جواز السفر المميز (استخراج واستلام نفس اليوم) — قيمة الخدمة المميزة", "500 ج.م", ""),
            PaperFee("خدمة جواز السفر العاجل (استلام يوم العمل التالي) — قيمة الخدمة العاجلة", "100 ج.م", ""),
        ),
        "criminal-record" to listOf(
            PaperFee("مكتب (مميكن) — الصحيفة المميكنة — الرسم", "42 ج.م", ""),
            PaperFee("مكتب (مميكن) — طابع الشهيد", "5 ج.م", ""),
            PaperFee("مكتب (ورقي عاجل/أحمر) — الورقية العاجلة — الرسم", "27 ج.م", ""),
            PaperFee("مكتب (ورقي عاجل/أحمر) — طابع الشهيد", "5 ج.م", ""),
            PaperFee("مكتب (ورقي عادي/أخضر) — الورقية العادية — الرسم", "23 ج.م", ""),
            PaperFee("مكتب (ورقي عادي/أخضر) — طابع الشهيد", "5 ج.م", ""),
            PaperFee("أونلاين بالتوصيل للمنزل — المميكنة أونلاين شاملة التوصيل بالبريد", "84 ج.م", ""),
            PaperFee("أونلاين بالتوصيل للمنزل — طابع الشهيد", "5 ج.م", ""),
        ),
        "integrated-card" to listOf(
            PaperFee("أونلاين/بنك ناصر أو فوري — رسوم إدارية عند التقديم", "50 ج.م", ""),
            PaperFee("عند الاستلام — مبلغ عند استلام البطاقة", "110 ج.م", ""),
        ),
        "driving" to emptyList(), // the authority publishes no tariff for this service
        "driving-renew" to emptyList(), // the authority publishes no tariff for this service
        "military-cert" to emptyList(), // the authority publishes no tariff for this service
        "travel-permit" to emptyList(), // the authority publishes no tariff for this service
        "work-stub" to emptyList(), // the authority publishes no tariff for this service
        "ration-card" to emptyList(), // the authority publishes no tariff for this service
        "insurance" to emptyList(), // the authority publishes no tariff for this service
    )

    // ---- Issuing bodies, read on their own pages (19 Dec 2026) -----------------------------------------
    val AUTHORITIES: List<PaperAuthority> = listOf(
        PaperAuthority(match = listOf(Regex("عدم التباس"), Regex("عدم الالتباس")), name = "الهيئة العامة للاستثمار والمناطق الحرة وجهاز تنمية التجارة الداخلية", where = "إلكترونيًا عبر بوابة مصر الرقمية، أو من مقار الجهات المختصة", how = "من حسابك على مصر الرقمية: خدمات السجل التجاري، ثم حجز اسم تجاري (شهادة عدم الالتباس)، وتستكمل بيانات الطلب وتقدمه إلكترونيًا.", url = "https://www.investinegypt.gov.eg/Arabic/NewsAndEvents/News/Pages/%D8%A5%D8%B7%D9%84%D8%A7%D9%82-%D9%85%D9%86%D8%B8%D9%88%D9%85%D8%A9-%D8%B4%D9%87%D8%A7%D8%AF%D8%A9-%D8%B9%D8%AF%D9%85-%D8%A7%D9%84%D8%A7%D9%84%D8%AA%D8%A8%D8%A7%D8%B3-%D9%88%D8%AD%D8%AC%D8%B2-%D8%A7%D9%84%D8%A7%D8%B3%D9%85-%D8%A7%D9%84%D8%AA%D8%AC%D8%A7%D8%B1%D9%8A-%D8%A5%D9%84%D9%83%D8%AA%D8%B1%D9%88%D9%86%D9%8A%D9%8B%D8%A7-%D8%B9%D8%A8%D8%B1-%D8%A8%D9%88%D8%A7%D8%A8%D8%A9-%D9%85%D8%B5%D8%B1-%D8%A7%D9%84%D8%B1%D9%82%D9%85%D9%8A%D8%A9.aspx", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("معادلة")), name = "المجلس الأعلى للجامعات — الإدارة العامة لمعادلة الدرجات العلمية", where = "مبنى جامعة القاهرة، الجيزة (التقديم أونلاين والأوراق بالبريد)", how = "قدّم طلب معادلة جديد على بوابة المجلس الأعلى للجامعات (الخدمات الإلكترونية ← معادلة الدرجات العلمية)، واطبع تقرير الطلب وابعته بالبريد السريع مع أصول المستندات أو صور موثقة أو صورة طبق الأصل، ومعاهم إيصال سداد المقابل المادي. الإجراءات ما بتبدأش غير لما الطلب يوصل المجلس.", url = "https://scu.eg/faq_categories/%d8%a7%d9%84%d9%85%d8%b3%d8%aa%d9%86%d8%af%d8%a7%d8%aa-%d8%a7%d9%84%d9%85%d8%b7%d9%84%d9%88%d8%a8%d8%a9-%d9%88-%d8%a7%d8%ac%d8%b1%d8%a7%d8%a1%d8%a7%d8%aa-%d8%a7%d9%84%d9%85%d8%b9%d8%a7%d8%af%d9%84/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("قيد دراسي"), Regex("القيد الدراسي"), Regex("إثبات القيد"), Regex("بيان قيد"), Regex("قيد طالب")), name = "المدرسة أو الإدارة التعليمية التابعة لها", where = "الإدارة التعليمية التابعة للمدرسة", how = "في الجيزة بيتطلب أونلاين من موقع المديرية (gizaedu.net) والبيان المطبوع معتمد بعد ما الإدارة تسجل البيانات، والتسليم من الإدارة أو بتوصيل. في محافظات تانية بيتطلب من المدرسة أو الإدارة مباشرة.", url = "https://www.gizaedu.net/Statement/Create", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("برنت التأمينات"), Regex("بيان حالة تأمينية"), Regex("مدة تأمينية"), Regex("شهادة تأمينية")), name = "الهيئة القومية للتأمين الاجتماعي", where = "أونلاين عبر مصر الرقمية، أو فروع الهيئة", how = "الاستعلام عن مدد الاشتراك والأجور لكل مدة متاح على مصر الرقمية في خدمات التأمين الاجتماعي.", url = "https://digital.gov.eg/categories/NOSI-03", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("إيصال كهرباء"), Regex("فاتورة كهرباء"), Regex("إيصال الكهرباء"), Regex("فاتورة الكهرباء"), Regex("كود المشترك")), name = "شركة توزيع الكهرباء التابعة للشركة القابضة لكهرباء مصر", where = "من الشركة التابعة ليك، والفواتير على منصة الشركة القابضة", how = "الاستعلام عن الفاتورة وسدادها متاح على منصة الكهرباء الرسمية (eservices.eehc.gov.eg).", url = "https://eservices.eehc.gov.eg/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("إيصال مياه"), Regex("فاتورة مياه"), Regex("إيصال المياه"), Regex("فاتورة المياه"), Regex("إيصال مياه من أقرب جار")), name = "شركة مياه الشرب والصرف الصحي التابعة للشركة القابضة", where = "من شركة المياه التابعة ليك، والمنصة الرقمية للشركة القابضة", how = "الاستعلام عن الفاتورة ودفعها ومتابعة الفواتير لكل اشتراك متاح على المنصة الرقمية الرسمية (dsp.hcww.com.eg).", url = "https://dsp.hcww.com.eg/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("بطاقة إقامة"), Regex("إقامة الأجانب"), Regex("إقامة سارية للأجنبي")), name = "الإدارة العامة للجوازات والهجرة والجنسية — وزارة الداخلية", where = "أقسام الجوازات اللي فيها خدمات إقامة للأجانب (الديوان العام، القاهرة الجديدة، الأميرية، الجيزة، الإسكندرية، وغيرها)", how = "قدّم الطلب على النموذج المعد في الإدارة العامة للجوازات لأي غرض أو للتجديد، ومعه إيصال تحويل الرسوم من الدولار أو ما يعادله، بصلاحية ما تزيدش عن 15 يوم من تاريخ التحويل، من بنك أو شركة صرافة معتمدة.", url = "https://moi.gov.eg/passports/accommodation/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("نقل ملكية اشتراك مياه"), Regex("تغيير مشترك المياه"), Regex("نقل اشتراك المياه")), name = "شركة مياه الشرب والصرف الصحي التابعة للشركة القابضة", where = "من شركة المياه التابعة ليك، والمنصة الرقمية للشركة القابضة", how = "المنصة الرقمية الرسمية بتعرض خدمات الاشتراك ومتابعة الفواتير لكل اشتراك (dsp.hcww.com.eg).", url = "https://dsp.hcww.com.eg/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("قرار وصاية"), Regex("إقرار الوصاية")), name = "مركز خدمات مصر", where = "مركز خدمات مصر", url = "https://www.khadamatmisr.gov.eg/node/98", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("كشف الإعاقة"), Regex("اللجان الطبية")), name = "المجالس الطبية المتخصصة", where = "المجالس الطبية المتخصصة (الكشف بيتم بعد حجز ميعاد)", how = "سجّل بياناتك على موقع المجالس الطبية المتخصصة تحجز ميعاد الكشف، وتقدر تعدّل الميعاد لو ما حضرتش، وتحجز مواعيد استكمال الأبحاث، وتستعلم عن ميعاد الكشف.", url = "https://www.smcegy.com/Site/News/Details.aspx?Id=106", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("براءة الذمة")), name = "مركز خدمات مصر", where = "مركز خدمات مصر", url = "https://www.khadamatmisr.gov.eg/node/92", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*اللياقة\\s+الطبية\\s+لرخصة\\s+القيادة\\s+الخاصة\\s+بشهادتين\\s+طبيتين")), name = "شهادتان طبيتان من طبيب باطنة وطبيب عيون", where = "عند طبيب باطنة وطبيب عيون، وبعدها إدارة المرور التابعة لمحل إقامتك", how = "إثبات اللياقة الطبية بموجب شهادتين طبيتين (باطني – عيون)، وبيتقدموا مع باقي أوراق الرخصة في إدارة المرور التابعة لمحل الإقامة.", url = "http://www.alexandria.gov.eg/services/traffic5/traffic_services/license9.html", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*ما\\s+يثبت\\s+شخصيتك\\s+ومحل\\s+إقامتك\\s+وسنك:\\s+البطاقة(?=[\\s\\S]*الشخصية\\s+أو\\s+العائلية)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية (بطاقة الرقم القومي)", where = "إدارة المرور التابعة لمحل إقامتك", how = "الصفحة الرسمية لاستخراج رخصة قيادة خاصة أو دراجة نارية بتطلب ما يثبت شخصية طالب الترخيص ومحل إقامته (بطاقة الرقم القومي)، وألا يقل السن عن 18 سنة، والرخصة تُستخرج من مرور محل الإقامة.", url = "http://www.alexandria.gov.eg/services/traffic5/traffic_services/license9.html", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*للإناث:\\s+مستند\\s+الحالة\\s+الاجتماعية\\s+إن\\s+لم\\s+تُذكر(?=[\\s\\S]*بالبطاقة؛\\s+والقائمة\\s+تذكر)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية (مستند الحالة الاجتماعية) · شركة تأمين (وثيقة تأمين لرعاية المسافر بالخارج)", where = "مركز خدمات مصر أو قسم الجوازات · من شركة التأمين", how = "المستند: مستند إثبات الحالة الاجتماعية للإناث إن لم يكن مذكورًا في البطاقة. صفحة جواز السفر جديد/تجديد بمركز خدمات مصر بتدرجه ضمن الأوراق المطلوبة للإناث. · المستند: وثيقة تأمين لرعاية المسافر بالخارج سارية طوال مدة سريان جواز السفر، ومدرجة في قائمة مركز خدمات مصر لجواز السفر جديد/تجديد.", url = "https://www.khadamatmisr.gov.eg/node/54", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*للنسخة\\s+أونلاين\\s+فقط:\\s+لا\\s+توجد\\s+مستندات\\s+مدرجة،(?=[\\s\\S]*ويشترط\\s+أن\\s+شهادة)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أونلاين على بوابة مصر الرقمية بعد تسجيل الدخول", how = "خدمة إصدار شهادة وفاة مميكنة مطبوعة مسبقًا: قسم المستندات المطلوبة مكتوب فيه «لا يوجد»، والشرط إن شهادة الوفاة تكون مطبوعة سابقًا ومقدم الطلب أحد أقارب الدرجة الأولى.", url = "https://digital.gov.eg/categories/terms/%D8%A7%D8%B5%D8%AF%D8%A7%D8%B1-%D8%B4%D9%87%D8%A7%D8%AF%D8%A9-%D9%88%D9%81%D8%A7%D8%A9-%D9%85%D9%85%D9%8A%D9%83%D9%86%D8%A9-%D9%85%D8%B7%D8%A8%D9%88%D8%B9%D8%A9-%D9%85%D8%B3%D8%A8%D9%82%D8%A7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*ما\\s+يثبت\\s+شخصيتك\\s+ومحل\\s+إقامتك،\\s+وشهادة\\s+الوفاء(?=[\\s\\S]*بالغرامات\\s+المحكوم\\s+بها)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "إدارة المرور التابعة لمحل إقامتك", how = "صفحة تجديد رخصة قيادة خاصة أو دراجة نارية: تقديم ما يثبت شخصية طالب التجديد ومحل إقامته ببطاقة الرقم القومي، وشهادة براءة الذمة (شهادة مخالفات)، مع شهادتين طبيتين.", url = "http://www.alexandria.gov.eg/services/traffic5/traffic_services/license11.html", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*النقل\\s+بين\\s+المحافظات:\\s+بيانات\\s+المحافظة\\s+الجديدة،\\s+والطلب(?=[\\s\\S]*لمالك\\s+البطاقة\\s+ورب)")), name = "وزارة التموين والتجارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (خدمات التموين) بعد تسجيل الدخول", how = "خدمة «نقل من محافظة إلى أخرى» على مصر الرقمية: المستند المطلوب «بيانات المحافظة الجديدة»، والطلب لمالك البطاقة (رب الأسرة) فقط، وبشرط ألا تنطبق عليه شروط الاستبعاد من التموين.", url = "https://digital.gov.eg/categories/terms/%D9%86%D9%82%D9%84-%D9%85%D9%86-%D9%85%D8%AD%D8%A7%D9%81%D8%B8%D8%A9-%D8%A5%D9%84%D9%89-%D8%A3%D8%AE%D8%B1%D9%89", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*ضم\\s+الأسرة:\\s+بيانات\\s+الأفراد،\\s+وهم\\s+أحياء\\s+ومسجلون(?=[\\s\\S]*على\\s+بطاقات\\s+أخرى)")), name = "وزارة التموين والتجارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (خدمات التموين) بعد تسجيل الدخول", how = "خدمة «ضم أفراد أسرتى»: المستند «بيانات أفراد الأسرة الذين سيتم ضمهم»، وبشرط أن يكونوا أحياء ومقيدين على بطاقة تموينية أخرى وليسوا أرباب أسر، والطلب لرب الأسرة فقط.", url = "https://digital.gov.eg/categories/terms/%D8%B6%D9%85-%D8%A3%D9%81%D8%B1%D8%A7%D8%AF-%D8%A3%D8%B3%D8%B1%D8%AA%D9%89", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*بدل\\s+فاقد\\s+أو\\s+تالف\\s+على\\s+مصر\\s+الرقمية:(?=[\\s\\S]*لا\\s+توجد\\s+مستندات)")), name = "وزارة التموين والتجارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (خدمات التموين) بعد تسجيل الدخول", how = "خدمة «إصدار بدل تالف أو فاقد لبطاقة تموين» على مصر الرقمية: قسم المستندات المطلوبة مكتوب فيه «لا يوجد»، والشرط إن مالك البطاقة (رب الأسرة) هو اللي يطلب، وألا تنطبق عليه شروط الاستبعاد.", url = "https://digital.gov.eg/categories/terms/%D8%A5%D8%B5%D8%AF%D8%A7%D8%B1-%D8%A8%D8%AF%D9%84-%D8%AA%D8%A7%D9%84%D9%81-%D8%A3%D9%88-%D9%81%D8%A7%D9%82%D8%AF-%D9%84%D8%A8%D8%B7%D8%A7%D9%82%D8%A9-%D8%AA%D9%85%D9%88%D9%8A%D9%86", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*الفصل\\s+الذاتي:\\s+عضو\\s+في\\s+بطاقة\\s+وليس\\s+رب(?=[\\s\\S]*الأسرة،\\s+مع\\s+عدم)")), name = "وزارة التموين والتجارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (خدمات التموين) بعد تسجيل الدخول", how = "خدمة «فصل نفسي» على مصر الرقمية: المستند «بيانات المحافظة الجديدة»، والشرط إن المواطن يكون عضوًا في البطاقة وليس رب الأسرة، وألا تنطبق عليه شروط الاستبعاد.", url = "https://digital.gov.eg/categories/terms/%D9%81%D8%B5%D9%84-%D9%86%D9%81%D8%B3%D9%8A", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*مركز\\s+خدمات\\s+مصر\\s+لخدمة\\s+قيد\\s+عائلي\\s+مطبوع(?=[\\s\\S]*مسبقًا\\s+يدرج\\s+صور)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "مركز خدمات مصر (فروع القاهرة والإسكندرية وأسوان وشرم الشيخ)", how = "خدمة قيد عائلي مطبوع مسبقًا بمركز خدمات مصر بتدرج: صور بطاقات الزوجين، وقسيمة الزواج أو الطلاق، وشهادات ميلاد الأطفال إن وجد، وشهادات الوفاة إن وجد.", url = "https://www.khadamatmisr.gov.eg/node/66", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*تقديم\\s+الرخصة\\s+التالفة")), name = "الإدارة العامة للمرور — وزارة الداخلية", where = "وحدة المرور أو مركز خدمات مصر", how = "المستند: الرخصة التالفة. خدمة بدل تالف رخصة قيادة بمركز خدمات مصر بتطلب الرخصة التالفة وبطاقة الرقم القومي.", url = "https://www.khadamatmisr.gov.eg/node/45", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*لازم\\s+تكون\\s+متسجلة\\s+في\\s+الأحوال\\s+المدنية")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أقرب سجل مدني أو منفذ لاستخراج البطاقة", how = "من مستندات استخراج بطاقة الرقم القومي لأول مرة على موقع قطاع الأحوال المدنية: «مطلوب التأكد من تسجيل وقائع الزواج والطلاق والوفاة على قاعدة البيانات إن وجدت».", fee = "50 جنيهًا عادي، 125 جنيهًا مستعجل، 175 جنيهًا فوري، 305 جنيهات عاجل في نفس اليوم", url = "https://cso.moi.gov.eg/about", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*الفحوصات\\s+والمرفقات\\s+حسب\\s+جهة\\s+الكشف\\s+والحالة")), name = "وزارة الصحة والسكان (جهة الكشف) ووزارة التضامن الاجتماعي", where = "مكتب التأهيل الاجتماعي التابع لمحل الإقامة، والكشف بعد حجز موعد على pod.mohp.gov.eg", how = "صفحة بطاقة إثبات الإعاقة والخدمات المتكاملة: التسجيل على موقع وزارة الصحة لحجز موعد الكشف الطبي مع إحضار جميع الفحوصات الطبية المطلوبة (بتتحدد حسب جهة الكشف)، والمستندات: 4 صور شخصية 4×6، وصورة بطاقة الرقم القومي أو شهادة الميلاد للأطفال، وإيصال الرسوم.", url = "https://www.moss.gov.eg/%d8%a7%d9%84%d8%ae%d8%af%d9%85%d8%a7%d8%aa/%d8%a7%d9%84%d8%a3%d8%b4%d8%ae%d8%a7%d8%b5-%d8%b0%d9%88%d9%8a-%d8%a7%d9%84%d8%a7%d8%b9%d8%a7%d9%82%d8%a9/%d8%a8%d8%b7%d8%a7%d9%82%d8%a9-%d8%a5%d8%ab%d8%a8%d8%a7%d8%aa-%d8%a7%d9%84%d8%a5%d8%b9%d8%a7%d9%82%d8%a9-%d9%88%d8%a7%d9%84%d8%ae%d8%af%d9%85%d8%a7%d8%aa-%d8%a7%d9%84%d9%85%d8%aa%d9%83%d8%a7%d9%85%d9%84%d8%a9-%d8%a7%d9%84%d8%a5%d8%af%d8%a7%d8%b1%d8%a9-%d8%a7%d9%84%d8%b9%d8%a7%d9%85%d8%a9-%d9%84%d9%84%d8%aa%d8%b3%d8%ac%d9%8a%d9%84-%d9%88%d8%a7%d9%84%d8%aa%d9%88%d8%ac%d9%8a%d9%87/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*لخدمة\\s+ضم\\s+أفراد\\s+أسرتي:\\s+بيانات\\s+أفراد\\s+الأسرة(?=[\\s\\S]*المطلوب\\s+ضمهم\\s+حسب)")), name = "وزارة التموين والتجارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (خدمات التموين) بعد تسجيل الدخول", how = "خدمة «ضم أفراد أسرتى» على مصر الرقمية: المستند المطلوب «بيانات أفراد الأسرة الذين سيتم ضمهم».", url = "https://digital.gov.eg/categories/terms/%D8%B6%D9%85-%D8%A3%D9%81%D8%B1%D8%A7%D8%AF-%D8%A3%D8%B3%D8%B1%D8%AA%D9%89", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*قائمة\\s+مستندات\\s+أول\\s+بطاقة\\s+لغير\\s+المقيدين\\s+وشروط(?=[\\s\\S]*استحقاقها\\s+الحالية\\s+غير)")), name = "وزارة التموين والتجارة الداخلية", where = "مكتب التموين التابع لمحل الإقامة", how = "دورة استخراج بطاقة تموينية ذكية جديدة للأسر غير المقيدة تموينيًا: يتقدم المواطن لمكتب التموين بتحرير النموذج طبقًا للقرار 84 لسنة 2009، ومعه صور بطاقة الرقم القومي لرب الأسرة والزوجة، وصور بطاقات أو شهادات ميلاد المستفيدين، والمستند الدال على استحقاق البطاقة.", url = "https://msit.gov.eg/?p=5039", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*القسيمة\\s+المميكنة\\s+المطبوعة\\s+قبل\\s+كده:\\s+مفيش\\s+مستندات(?=[\\s\\S]*مدرجة،\\s+ومقدم\\s+الطلب)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (digital.gov.eg) بعد تسجيل الدخول، والتوصيل للعنوان", how = "خدمة إصدار قسيمة زواج مميكنة مطبوعة مسبقًا: قسم المستندات المطلوبة مكتوب فيه «لا يوجد»، ومقدم الطلب صاحب الشأن، وبشرط إن القسيمة تكون مطبوعة سابقًا.", url = "https://digital.gov.eg/categories/terms/%D8%A5%D8%B5%D8%AF%D8%A7%D8%B1-%D9%82%D8%B3%D9%8A%D9%85%D8%A9-%D8%B2%D9%88%D8%A7%D8%AC-%D9%85%D9%85%D9%8A%D9%83%D9%86%D8%A9-%D9%85%D8%B7%D8%A8%D9%88%D8%B9%D8%A9-%D9%85%D8%B3%D8%A8%D9%82%D8%A7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*يشترط\\s+طباعة\\s+الشهادة\\s+سابقًا،\\s+وبيانات\\s+الزوجين\\s+ثلاثية(?=[\\s\\S]*أو\\s+رباعية،\\s+وتاريخ)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (digital.gov.eg) بعد تسجيل الدخول، والتوصيل للعنوان", how = "شروط استخراج قسيمة الزواج المميكنة على مصر الرقمية: لازم تكون الشهادة مطبوعة سابقًا، وبيانات الزوج والزوجة ثلاثي أو رباعي، وتاريخ الزواج بعد أبريل 1962.", url = "https://digital.gov.eg/categories/terms/%D8%A5%D8%B5%D8%AF%D8%A7%D8%B1-%D9%82%D8%B3%D9%8A%D9%85%D8%A9-%D8%B2%D9%88%D8%A7%D8%AC-%D9%85%D9%85%D9%8A%D9%83%D9%86%D8%A9-%D9%85%D8%B7%D8%A8%D9%88%D8%B9%D8%A9-%D9%85%D8%B3%D8%A8%D9%82%D8%A7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*خدمة\\s+فصل\\s+نفسي\\s+تخص\\s+عضوًا\\s+مقيدًا\\s+أصلًا(?=[\\s\\S]*وليس\\s+رب\\s+الأسرة؛)")), name = "وزارة التموين والتجارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (خدمات التموين) بعد تسجيل الدخول", how = "خدمة «فصل نفسي»: لازم يكون المواطن عضوًا في البطاقة وليس رب الأسرة (رب الأسرة ما ينفصلش)، وألا تنطبق عليه شروط الاستبعاد.", url = "https://digital.gov.eg/categories/terms/%D9%81%D8%B5%D9%84-%D9%86%D9%81%D8%B3%D9%8A", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*قائمة\\s+أوراق\\s+إضافة\\s+مولود\\s+أو\\s+فرد\\s+غير(?=[\\s\\S]*مقيد\\s+من\\s+قبل)")), name = "وزارة التموين والتجارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (خدمات التموين) بعد تسجيل الدخول", how = "خدمة «ضم أفراد أسرتى» على مصر الرقمية لضم أفراد الأسرة غير المقيدين على بطاقته: المستند «بيانات أفراد الأسرة الذين سيتم ضمهم»، وبشرط أن يكونوا أحياء ومقيدين على بطاقة تموينية أخرى وليسوا أرباب أسر.", url = "https://digital.gov.eg/categories/terms/%D8%B6%D9%85-%D8%A3%D9%81%D8%B1%D8%A7%D8%AF-%D8%A3%D8%B3%D8%B1%D8%AA%D9%89", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*الورق\\s+اللي\\s+يثبت\\s+التغيير:\\s+الوظيفة،\\s+أو\\s+جهة(?=[\\s\\S]*العمل،\\s+أو\\s+الحالة)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أقرب سجل مدني أو منفذ لاستخراج البطاقة", how = "إعادة إنتاج بطاقة الرقم القومي (تغيير بيانات): استمارة الحصول على البطاقة مع اختيار سبب الطلب «تغيير بيانات»، وتقديم المستند الدال على التغيير في البيانات (الوظيفة / جهة العمل / الحالة العلمية / الحالة الاجتماعية / الديانة).", fee = "50 جنيهًا للاستمارة العادية، 125 مستعجل، 175 فوري", url = "https://cso.moi.gov.eg/about", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*لمصر\\s+الرقمية،\\s+القسيمة\\s+المميكنة\\s+المطبوعة\\s+سابقًا:\\s+لا(?=[\\s\\S]*توجد\\s+مستندات\\s+مدرجة،)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (digital.gov.eg) بعد تسجيل الدخول، والتوصيل للعنوان", how = "خدمة إصدار قسيمة زواج مميكنة مطبوعة مسبقًا: المستندات المطلوبة «لا يوجد»، ومقدم الطلب صاحب الشأن، وبشرط إن الشهادة تكون مطبوعة سابقًا.", url = "https://digital.gov.eg/categories/terms/%D8%A5%D8%B5%D8%AF%D8%A7%D8%B1-%D9%82%D8%B3%D9%8A%D9%85%D8%A9-%D8%B2%D9%88%D8%A7%D8%AC-%D9%85%D9%85%D9%8A%D9%83%D9%86%D8%A9-%D9%85%D8%B7%D8%A8%D9%88%D8%B9%D8%A9-%D9%85%D8%B3%D8%A8%D9%82%D8%A7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*النص\\s+يذكر\\s+الاطلاع\\s+والإحضار،\\s+ولا\\s+يحدد\\s+رفعًا(?=[\\s\\S]*إلكترونيًا؛\\s+لا\\s+نستعير)")), name = "وزارة العمل — مكاتب التشغيل بمديريات القوى العاملة", where = "مكتب التشغيل التابع لمديرية القوى العاملة", how = "شروط شهادة القيد (كعب عمل) على موقع وزارة العمل بتكتب «(الأصل للاطلاع)» جنب المستندات (تحقيق الشخصية، المؤهل، الموقف من التجنيد)، والتقديم بمكاتب التشغيل يدويًا أو إلكترونيًا بالمكاتب المميكنة، ومفيش رفع إلكتروني مذكور في نفس الصفحة.", url = "https://www.labour.gov.eg/ar/%D8%A7%D9%84%D8%AE%D8%AF%D9%85%D8%A7%D8%AA/%D8%AE%D8%AF%D9%85%D8%A7%D8%AA-%D8%A7%D9%84%D9%85%D9%88%D8%A7%D8%B7%D9%86%D9%8A%D9%86/%D8%A7%D9%84%D8%AA%D8%B4%D8%BA%D9%8A%D9%84-%D9%88%D9%85%D8%B9%D9%84%D9%88%D9%85%D8%A7%D8%AA-%D8%B3%D9%88%D9%82-%D8%A7%D9%84%D8%B9%D9%85%D9%84/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*لازم\\s+تكون\\s+الشهادة\\s+مطبوعة\\s+قبل\\s+كده،\\s+وبيانات(?=[\\s\\S]*الزوجين\\s+ثلاثية\\s+أو)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (digital.gov.eg) بعد تسجيل الدخول، والتوصيل للعنوان", how = "شروط استخراج قسيمة الزواج المميكنة على مصر الرقمية: مطبوعة سابقًا، وبيانات الزوجين ثلاثي أو رباعي، وتاريخ الزواج بعد أبريل 1962، ومقدم الطلب صاحب الشأن.", url = "https://digital.gov.eg/categories/terms/%D8%A5%D8%B5%D8%AF%D8%A7%D8%B1-%D9%82%D8%B3%D9%8A%D9%85%D8%A9-%D8%B2%D9%88%D8%A7%D8%AC-%D9%85%D9%85%D9%8A%D9%83%D9%86%D8%A9-%D9%85%D8%B7%D8%A8%D9%88%D8%B9%D8%A9-%D9%85%D8%B3%D8%A8%D9%82%D8%A7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*الأوراق\\s+الحضورية\\s+وبلاغ\\s+الفقد\\s+حسب\\s+القناة\\s+لم(?=[\\s\\S]*تتحقق؛\\s+صفحة\\s+المركز)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أقرب سجل مدني أو منفذ لاستخراج البطاقة", how = "إعادة إنتاج بطاقة الرقم القومي (بدل فاقد/تالف): المستند المطلوب هو استمارة الحصول على البطاقة مع تعليم سبب الطلب «بدل فاقد/تالف» — مفيش محضر فقد مطلوب في القائمة المنشورة لقطاع الأحوال المدنية.", fee = "175 جنيهًا لبدل فاقد/تالف أونلاين", url = "https://cso.moi.gov.eg/about", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*قائمة\\s+مركز\\s+خدمات\\s+مصر\\s+المنشورة\\s+لبدل\\s+الفاقد:(?=[\\s\\S]*بطاقة\\s+الرقم\\s+القومي)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "مركز خدمات مصر (فروع القاهرة والإسكندرية وأسوان وشرم الشيخ)", how = "خدمة بدل فاقد رقم قومي بمركز خدمات مصر: بطاقة الرقم القومي القديمة، وفي حالة الزواج مطلوب قسيمة الزواج.", url = "https://www.khadamatmisr.gov.eg/node/62", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*للتالف\\s+بمركز\\s+خدمات\\s+مصر:\\s+البطاقة\\s+التالفة\\s+وشهادة(?=[\\s\\S]*الزواج\\s+في\\s+حالة)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "مركز خدمات مصر (فروع القاهرة والإسكندرية وأسوان وشرم الشيخ)", how = "خدمة إصدار بطاقة رقم قومي بدل تالف بمركز خدمات مصر: البطاقة التالفة، وفي حالة الزوج أو الزوجة يتم طلب شهادة الزواج.", url = "https://www.khadamatmisr.gov.eg/node/64", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*عند\\s+عدم\\s+الاستدلال\\s+على\\s+رقم:\\s+أصل\\s+شهادة(?=[\\s\\S]*الميلاد\\s+المميكنة\\s+للاطلاع)")), name = "الهيئة القومية للتأمين الاجتماعي", where = "مكتب التأمينات التابع لمحل الإقامة أو مركز خدمات مصر", how = "خدمة تسجيل رقم تأميني بمركز خدمات مصر: المستند المطلوب صورة شهادة الميلاد المميكنة.", url = "https://www.khadamatmisr.gov.eg/node/60", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*الرقم\\s+التأميني،\\s+ويُستخرج\\s+من\\s+مكتب\\s+التأمينات\\s+التابع(?=[\\s\\S]*له\\s+محل\\s+الإقامة)")), name = "الهيئة القومية للتأمين الاجتماعي", where = "مكتب التأمينات التابع لمحل الإقامة أو موقع الهيئة", how = "الرقم التأميني مطلوب ضمن مستندات شهادة القيد (كعب عمل)، ويُستخرج من مكتب التأمينات التابع له محل الإقامة أو من موقع هيئة التأمينات الاجتماعية الإلكتروني.", url = "https://www.labour.gov.eg/ar/%D8%A7%D9%84%D8%AE%D8%AF%D9%85%D8%A7%D8%AA/%D8%AE%D8%AF%D9%85%D8%A7%D8%AA-%D8%A7%D9%84%D9%85%D9%88%D8%A7%D8%B7%D9%86%D9%8A%D9%86/%D8%A7%D9%84%D8%AA%D8%B4%D8%BA%D9%8A%D9%84-%D9%88%D9%85%D8%B9%D9%84%D9%88%D9%85%D8%A7%D8%AA-%D8%B3%D9%88%D9%82-%D8%A7%D9%84%D8%B9%D9%85%D9%84/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*مركز\\s+خدمات\\s+مصر\\s+لخدمة\\s+إصدار\\s+وثيقة\\s+زواج(?=[\\s\\S]*مميكنة\\s+يدرج\\s+بطاقة)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "مركز خدمات مصر (فروع القاهرة والإسكندرية وأسوان وشرم الشيخ)", how = "خدمة إصدار وثيقة زواج مميكنة بمركز خدمات مصر: المستند المطلوب بطاقة المواطن.", url = "https://www.khadamatmisr.gov.eg/node/10", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*اسأل\\s+مكتب\\s+الصحة\\s+عن\\s+قائمة\\s+المستندات\\s+المناسبة(?=[\\s\\S]*لحالتك\\s+وعدد\\s+الصور)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أقرب موقع سجل مدني لمحل الإقامة", how = "استخراج شهادة الميلاد المميكنة: نموذج (40) طلب الحصول على صورة وثيقة أو مستند، وفي حالة عدم الاستدلال أو اختلاف بيانات الميلاد على الحاسب يلزم إرفاق مستخرج شهادة الميلاد الورقي أو صورة ضوئية معتمدة.", fee = "45 جنيهًا لأول مرة، 25 جنيهًا لتاني مرة (سجل مدني)؛ 80 و65 جنيهًا أونلاين", url = "https://cso.moi.gov.eg/about", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*الأول\\s+المميكن\\s+بشرط\\s+عدم\\s+استخراج\\s+شهادة\\s+ميلاد(?=[\\s\\S]*مميكنة\\s+سابقًا؛\\s+النسخة)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (digital.gov.eg) بعد تسجيل الدخول، والتوصيل للعنوان", how = "الأول المميكن: بيتصدر بشرط عدم استخراج شهادة ميلاد مميكنة سابقًا، والمستندات المطلوبة «لا يوجد»، ومقدم الطلب صاحب الشأن أو أحد أقاربه من الدرجة الأولى. · النسخة: خدمة «شهادة الميلاد» على مصر الرقمية لاستخراج شهادة مميكنة بعد أول مرة، بشرط استخراج شهادة ميلاد مميكنة مطبوعة سابقًا، والمستندات المطلوبة «لا يوجد».", url = "https://digital.gov.eg/categories/terms/%D8%A7%D8%B5%D8%AF%D8%A7%D8%B1-%D8%B4%D9%87%D8%A7%D8%AF%D8%A9-%D9%85%D9%8A%D9%84%D8%A7%D8%AF-%D9%85%D9%85%D9%8A%D9%83%D9%86%D8%A9-%D9%84%D8%A3%D9%88%D9%84-%D9%85%D8%B1%D8%A9", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*بدل\\s+فاقد\\s+أو\\s+تالف\\s+على\\s+مصر\\s+الرقمية:(?=[\\s\\S]*قسم\\s+المستندات\\s+في)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (digital.gov.eg) بعد تسجيل الدخول، والتوصيل للعنوان", how = "خدمتي بدل فاقد وبدل تالف بطاقة الرقم القومي على مصر الرقمية: قسم المستندات المطلوبة مكتوب فيه «لا يوجد»، والطلب أونلاين بعد تسجيل الدخول والتوصيل للعنوان.", url = "https://digital.gov.eg/categories/terms/%D8%A8%D8%AF%D9%84-%D9%81%D8%A7%D9%82%D8%AF-%D8%A8%D8%B7%D8%A7%D9%82%D8%A9-%D8%A7%D9%84%D8%B1%D9%82%D9%85-%D8%A7%D9%84%D9%82%D9%88%D9%85%D9%8A", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*مصر\\s+الرقمية،\\s+مستخرج\\s+نيابة\\s+الأسرة:\\s+لا\\s+توجد(?=[\\s\\S]*مستندات\\s+مدرجة؛\\s+تُدخل)")), name = "النيابة العامة — نيابات الأسرة", where = "أونلاين على مصر الرقمية، والتسليم بالبريد المصري أو المكتب الرقمي للنيابة", how = "مستخرج صورة رسمية من وثيقة الزواج من نيابة الأسرة: المستندات المطلوبة «لا يوجد»، وبتُدخل الرقم القومي للزوج والزوجة وبيانات الوثيقة (ونفس الشيء في نسخة الطلاق بالرقم القومي للمطلق والمطلقة).", url = "https://digital.gov.eg/categories/terms/%D9%85%D8%B3%D8%AA%D8%AE%D8%B1%D8%AC-%D8%B5%D9%88%D8%B1%D8%A9-%D8%B1%D8%B3%D9%85%D9%8A%D8%A9-%D9%85%D9%86-%D9%88%D8%AB%D9%8A%D9%82%D8%A9-%D8%B2%D9%88%D8%A7%D8%AC", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*للحضور\\s+في\\s+مركز\\s+خدمات\\s+مصر:\\s+البطاقة\\s+التالفة،(?=[\\s\\S]*وشهادة\\s+الزواج\\s+في)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "مركز خدمات مصر (فروع القاهرة والإسكندرية وأسوان وشرم الشيخ)", how = "خدمة إصدار بطاقة رقم قومي بدل تالف بمركز خدمات مصر: البطاقة التالفة، وفي حالة الزوج أو الزوجة يتم طلب شهادة الزواج.", url = "https://www.khadamatmisr.gov.eg/node/64", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*قائمة\\s+المركز\\s+تذكر\\s+وثيقة\\s+تأمين\\s+لرعاية\\s+المسافر(?=[\\s\\S]*بالخارج؛\\s+راجع\\s+متطلبات)")), name = "الإدارة العامة للجوازات والهجرة والجنسية — وزارة الداخلية", where = "مركز خدمات مصر أو قسم الجوازات", how = "قائمة مركز خدمات مصر لجواز السفر جديد/تجديد بتذكر «وثيقة تأمين لرعاية المسافر بالخارج سارية طوال مدة سريان جواز السفر».", url = "https://www.khadamatmisr.gov.eg/node/54", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*شروط\\s+البدل\\s+تذكر\\s+أصل\\s+المؤهل\\s+للاطلاع\\s+ولحملة(?=[\\s\\S]*المؤهلات،\\s+وبطاقة\\s+الرقم)")), name = "وزارة العمل — مكتب التشغيل", where = "أونلاين على مصر الرقمية أو مكتب التشغيل", how = "خدمة استخراج بدل لشهادة القيد (كعب عمل) على مصر الرقمية بتذكر: أصل المؤهل الدراسي للاطلاع، وبطاقة الرقم القومي، وأصل المؤهل لحملة المؤهلات، والرقم التأميني.", url = "https://digital.gov.eg/categories/terms/%D8%A7%D8%B3%D8%AA%D8%AE%D8%B1%D8%A7%D8%AC-%D8%A8%D8%AF%D9%84-%D9%84%D8%B4%D9%87%D8%A7%D8%AF%D8%A9-%D8%A7%D9%84%D9%82%D9%8A%D8%AF", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*للأونلاين\\s+على\\s+مصر\\s+الرقمية:\\s+لا\\s+توجد\\s+مستندات(?=[\\s\\S]*مدرجة،\\s+ومقدم\\s+الطلب)")), name = "وزارة التموين والتجارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (خدمات التموين) بعد تسجيل الدخول", how = "خدمة إصدار بدل تالف أو فاقد لبطاقة تموين على مصر الرقمية: المستندات المطلوبة «لا يوجد»، والطلب أونلاين لمالك البطاقة (رب الأسرة) وبشرط ألا تنطبق عليه شروط الاستبعاد.", url = "https://digital.gov.eg/categories/terms/%D8%A5%D8%B5%D8%AF%D8%A7%D8%B1-%D8%A8%D8%AF%D9%84-%D8%AA%D8%A7%D9%84%D9%81-%D8%A3%D9%88-%D9%81%D8%A7%D9%82%D8%AF-%D9%84%D8%A8%D8%B7%D8%A7%D9%82%D8%A9-%D8%AA%D9%85%D9%88%D9%8A%D9%86", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*مركز\\s+خدمات\\s+مصر\\s+يدرج\\s+بطاقة\\s+المواطن\\s+لكل(?=[\\s\\S]*من\\s+أول\\s+شهادة)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "مركز خدمات مصر (فروع القاهرة والإسكندرية وأسوان وشرم الشيخ)", how = "مركز خدمات مصر بيدرج «بطاقة المواطن» كمستند لكل من إصدار شهادة ميلاد مميكنة لأول مرة وإصدار شهادة مميكنة مطبوعة مسبقًا.", url = "https://www.khadamatmisr.gov.eg/node/7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*لخدمة\\s+مستخرج\\s+المركز:\\s+طرف\\s+الوثيقة\\s+أو\\s+قريب(?=[\\s\\S]*درجة\\s+أولى\\s+ببطاقة)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "مركز خدمات مصر (فروع القاهرة والإسكندرية وأسوان وشرم الشيخ)", how = "خدمة استخراج وثيقة (زواج/طلاق/تصادق...) بمركز خدمات مصر: لازم يكون أحد أطراف الوثيقة أو الأقارب من الدرجة الأولى أو وكيل أحد الأطراف؛ التحقق من الشخص ببطاقة الرقم القومي، والوكيل لازم أصل وصورة التوكيل.", url = "https://www.khadamatmisr.gov.eg/node/176", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*الصفحتان\\s+تطلبان\\s+إيصال\\s+رسوم\\s+إدارية\\s+لإرفاقه\\s+بالملف؛(?=[\\s\\S]*التعريفة\\s+الإجمالية\\s+الحالية)")), name = "وزارة التضامن الاجتماعي — الإدارة العامة للتسجيل والتوجيه", where = "مكتب التأهيل الاجتماعي التابع لمحل الإقامة", how = "صفحة بطاقة إثبات الإعاقة والخدمات المتكاملة بتطلب سداد مبلغ (50 جنيهًا) بالرقم القومي للشخص ذي الإعاقة مقابل رسوم إدارية، من أي فرع بنك ناصر الاجتماعي على الحساب 2/20912 أو من فوري على كود 8888، وتسليم الإيصال للمسؤول بالمكتب لإرفاقه بالملف.", fee = "50 جنيهًا رسوم إدارية", url = "https://www.moss.gov.eg/%d8%a7%d9%84%d8%ae%d8%af%d9%85%d8%a7%d8%aa/%d8%a7%d9%84%d8%a3%d8%b4%d8%ae%d8%a7%d8%b5-%d8%b0%d9%88%d9%8a-%d8%a7%d9%84%d8%a7%d8%b9%d8%a7%d9%82%d8%a9/%d8%a8%d8%b7%d8%a7%d9%82%d8%a9-%d8%a5%d8%ab%d8%a8%d8%a7%d8%aa-%d8%a7%d9%84%d8%a5%d8%b9%d8%a7%d9%82%d8%a9-%d9%88%d8%a7%d9%84%d8%ae%d8%af%d9%85%d8%a7%d8%aa-%d8%a7%d9%84%d9%85%d8%aa%d9%83%d8%a7%d9%85%d9%84%d8%a9-%d8%a7%d9%84%d8%a5%d8%af%d8%a7%d8%b1%d8%a9-%d8%a7%d9%84%d8%b9%d8%a7%d9%85%d8%a9-%d9%84%d9%84%d8%aa%d8%b3%d8%ac%d9%8a%d9%84-%d9%88%d8%a7%d9%84%d8%aa%d9%88%d8%ac%d9%8a%d9%87/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*رفع\\s+بطاقة\\s+خدمات\\s+متكاملة\\s+سارية\\s+لذوي\\s+الإعاقة؛(?=[\\s\\S]*قياس\\s+مهارة\\s+وترخيص)")), name = "وزارة العمل — مكتب التشغيل", where = "أونلاين على مصر الرقمية أو مكتب التشغيل", how = "شروط استخراج شهادة القيد على مصر الرقمية بتذكر «رفع مستند بطاقة الخدمات المتكاملة للأشخاص ذوي الإعاقة سارية»، و«شهادة قياس مستوى المهارة وترخيص مزاولة المهنة لمن يرغب في العمل بمهنة تختلف عن تخصصه الدراسي بناءً على طلبه».", url = "https://digital.gov.eg/categories/terms/%D8%A7%D8%B3%D8%AA%D8%AE%D8%B1%D8%A7%D8%AC-%D8%B4%D9%87%D8%A7%D8%AF%D8%A9-%D9%82%D9%8A%D8%AF", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*لذوي\\s+الإعاقة\\s+بطاقة\\s+خدمات\\s+متكاملة\\s+سارية،\\s+وللسائقين(?=[\\s\\S]*رخصة\\s+قيادة،\\s+وللمهن)")), name = "وزارة العمل — مكتب التشغيل", where = "أونلاين على مصر الرقمية أو مكتب التشغيل", how = "خدمة استخراج بدل لشهادة القيد على مصر الرقمية: لذوي الإعاقة كل المستندات السابقة + بطاقة الخدمات المتكاملة سارية؛ وللسائقين رخصة القيادة؛ والمهن الفنية بتحتاج شهادة قياس مستوى المهارة سارية وكارنيه مزاولة المهنة.", url = "https://digital.gov.eg/categories/terms/%D8%A7%D8%B3%D8%AA%D8%AE%D8%B1%D8%A7%D8%AC-%D8%A8%D8%AF%D9%84-%D9%84%D8%B4%D9%87%D8%A7%D8%AF%D8%A9-%D8%A7%D9%84%D9%82%D9%8A%D8%AF", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*قائمة\\s+مركز\\s+خدمات\\s+مصر\\s+لبدل\\s+فاقد\\s+أو(?=[\\s\\S]*تالف:\\s+إثبات\\s+الهوية)")), name = "الإدارة العامة للجوازات والهجرة والجنسية — وزارة الداخلية", where = "مركز خدمات مصر أو قسم الجوازات", how = "قائمة مركز خدمات مصر لجواز السفر بدل فاقد/تالف: شهادات القيد الدراسي للطلبة، وشهادة ميلاد رقم قومي لمن هم أقل من 15 سنة، وبطاقة الرقم القومي سارية لمن بلغ 15 سنة، وجواز سفر سابق إن وجد، ومستند الحالة الاجتماعية للإناث إن لم يُذكر بالبطاقة.", url = "https://www.khadamatmisr.gov.eg/node/53", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*مصر\\s+الرقمية\\s+للأول\\s+أو\\s+النسخة:\\s+لا\\s+توجد(?=[\\s\\S]*مستندات\\s+مدرجة؛\\s+اكتب)")), name = "مصلحة الأحوال المدنية — وزارة الداخلية", where = "أونلاين على بوابة مصر الرقمية (digital.gov.eg) بعد تسجيل الدخول، والتوصيل للعنوان", how = "خدمة الأول المميكن على مصر الرقمية: المستندات المطلوبة «لا يوجد»، وبيتُكتب اسم المستفيد واسم الأم بطريقة صحيحة، ومقدم الطلب صاحب الشأن أو أحد أقاربه من الدرجة الأولى. · النسخة: خدمة «شهادة الميلاد» على مصر الرقمية، والمستندات المطلوبة «لا يوجد»، وبيتُكتب اسم المستفيد واسم الأم بطريقة صحيحة، ومقدم الطلب صاحب الشأن أو قريب من الدرجة الأولى.", url = "https://digital.gov.eg/categories/terms/%D8%A7%D8%B5%D8%AF%D8%A7%D8%B1-%D8%B4%D9%87%D8%A7%D8%AF%D8%A9-%D9%85%D9%8A%D9%84%D8%A7%D8%AF-%D9%85%D9%85%D9%8A%D9%83%D9%86%D8%A9-%D9%84%D8%A3%D9%88%D9%84-%D9%85%D8%B1%D8%A9", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*لحملة\\s+المؤهلات:\\s+المؤهل\\s+\\(الأصل\\s+للإطلاع\\)،\\s+وشهادة\\s+الخبرة(?=[\\s\\S]*إن\\s+وجدت،\\s+وشهادة)")), name = "وزارة العمل — مكاتب التشغيل بمديريات القوى العاملة", where = "مكتب التشغيل التابع لمديرية القوى العاملة", how = "شهادة قيد (كعب عمل) لحملة المؤهلات على موقع وزارة العمل: المؤهل (الأصل للاطلاع)، وشهادة الخبرة إن وجدت، وشهادة قياس مستوى المهارة وترخيص مزاولة الحرفة لمن يرغب في العمل بمهنة تختلف عن تخصصه الدراسي وبناءً على طلبه.", url = "https://www.labour.gov.eg/ar/%D8%A7%D9%84%D8%AE%D8%AF%D9%85%D8%A7%D8%AA/%D8%AE%D8%AF%D9%85%D8%A7%D8%AA-%D8%A7%D9%84%D9%85%D9%88%D8%A7%D8%B7%D9%86%D9%8A%D9%86/%D8%A7%D9%84%D8%AA%D8%B4%D8%BA%D9%8A%D9%84-%D9%88%D9%85%D8%B9%D9%84%D9%88%D9%85%D8%A7%D8%AA-%D8%B3%D9%88%D9%82-%D8%A7%D9%84%D8%B9%D9%85%D9%84/", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*للعامل\\s+الفني:\\s+شهادة\\s+قياس\\s+مستوى\\s+المهارة\\s+وترخيص(?=[\\s\\S]*بمزاولة\\s+الحرفة\\s+لإحدى)")), name = "وزارة العمل — مكتب التشغيل · الجهة الإدارية المختصة (وزارة الصحة للمهن الطبية) · الإدارة العامة للمرور — وزارة الداخلية · وزارة الصحة والسكان", where = "أونلاين على مصر الرقمية أو مكتب التشغيل · أونلاين على مصر الرقمية · وحدة المرور التابعة لمحل الإقامة · مكتب الصحة", how = "المستند: شهادة قياس مستوى المهارة وترخيص بمزاولة الحرفة لإحدى الحرف الواردة بجدول المهن (القرار الوزاري 196 لسنة 2003) — مطلوبة في كعب عمل العامل الفني، وخدمة استخراج شهادة قياس مستوى المهارة منشورة على مصر الرقمية. · المستند: رخصة مزاولة المهنة للمهن اللي القانون بيلزمها ترخيص مثل الممرضين — منشورة على مصر الرقمية كخدمة استخراج ترخيص مزاولة مهنة. · المستند: رخصة القيادة المهنية للسائقين — مطلوبة في كعب عمل العامل الفني حسب صفحة وزارة العمل. · المستند: شهادة صحية سارية أو إيصال الاستلام للعاملين في مجال التغذية — مطلوبة في كعب عمل العامل الفني حسب صفحة وزارة العمل.", url = "https://digital.gov.eg/categories/terms/%D8%A7%D8%B3%D8%AA%D8%AE%D8%B1%D8%A7%D8%AC-%D8%B4%D9%87%D8%A7%D8%AF%D8%A9-%D9%82%D9%8A%D8%A7%D8%B3-%D9%85%D8%B3%D8%AA%D9%88%D9%89-%D9%85%D9%87%D8%A7%D8%B1%D8%A9", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*جواز\\s+السفر\\s+للأجنبي\\s+\\(يلزم\\s+وجود\\s+إقامة\\s+سارية\\)")), name = "الإدارة العامة للجوازات والهجرة والجنسية — وزارة الداخلية", where = "أقسام الجوازات أو مركز خدمات مصر", how = "من مستندات تأسيس شركة مساهمة: صور إثبات الشخصية للوكيل لازم تكون سارية وواضحة، وبالنسبة للأجنبي جواز السفر بشرط وجود إقامة سارية. · بند 9 في قائمة شركة الشخص الواحد: صور إثبات شخصية الوكيل (سارية وواضحة) بعد الاطلاع على الأصل — رقم قومي للمصري، وجواز سفر للأجنبي بشرط وجود إقامة سارية.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*جوازات\\s+السفر\\s+للأجانب")), name = "الإدارة العامة للجوازات والهجرة والجنسية — وزارة الداخلية", where = "أقسام الجوازات أو مركز خدمات مصر", how = "من صور إثبات الشخصية للمؤسسين أو الشركاء: رقم قومي للمصريين، وجوازات السفر للأجانب (مع جواز طلب الاطلاع على الأصل).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*قرار\\s+رئيس\\s+الهيئة\\s+بالتقسيم")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "من مستندات انقسام شركة قائمة إلى أكثر من شركة: قرار رئيس الهيئة بالتقسيم.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*تقرير\\s+تقييم\\s+الحصة\\s+العينية(?!\\s*\\()")), name = "اللجنة المشكلة بقرار رئيس الهيئة العامة للاستثمار", where = "بتتحدد بقرار الهيئة", how = "تقرير تقييم الحصة العينية بيتقدم في حالات الحصة العينية وتغيير الشكل القانوني والانقسام، ولشركات المساهمة لازم أصل تقرير اللجنة المشكلة من الهيئة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*مشروع\\s+عقد\\s+التقسيم\\s+والمعتمد\\s+من\\s+الهيئة")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "من مستندات الانقسام: مشروع عقد التقسيم معتمد من الهيئة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*12\\-في\\s+حالة\\s+وجود\\s+حصة\\s+عينية\\s+عند\\s+التأسيس")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "بند 12 في قائمة المستندات: في حالة وجود حصة عينية عند التأسيس، لشركات المساهمة/التوصية بالأسهم يقدم أصل تقرير اللجنة المشكلة من الهيئة بتقييم الحصة العينية.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*10\\-صور\\s+إثبات\\s+الشخصية\\s+\\(سارية\\s+واضحة\\)\\s+للوكيل\\s+\\(الاطلاع(?=[\\s\\S]*علي\\s+الأصل\\)\\s+:)")), name = "مصلحة الأحوال المدنية / الجوازات — وزارة الداخلية", where = "مع الوكيل نفسه", how = "بند 10: صور إثبات شخصية سارية وواضحة للوكيل مع الاطلاع على الأصل (رقم قومي للمصري، وجواز سفر بإقامة سارية للأجنبي).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*في\\s+حالة\\s+منطقة\\s+حرة\\s+خاصة\\s+:\\s+استيفاء(?=[\\s\\S]*موافقة\\s+مجلس\\s+الوزراء)")), name = "مجلس الوزراء", where = "بقرار من مجلس الوزراء قبل التأسيس", how = "بند 13: للعمل بنظام المناطق الحرة، في حالة منطقة حرة خاصة لازم استيفاء موافقة مجلس الوزراء قبل التأسيس.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*8\\-نماذج\\s+التعريف\\s+بالمستثمر\\s+عن\\s+المساهمين\\s+الأجانب\\s+كمستند(?=[\\s\\S]*\\+\\s+صورتها\\s+علي)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "بند 8: نماذج التعريف بالمستثمر عن المساهمين الأجانب كمستند + صورتها على CD.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*من\\s+جميع\\s+المؤسسين\\s+في\\s+حالة\\s+الشركات\\s+المساهمة(?=[\\s\\S]*\\(عدد\\s+المؤسسين\\s+لا)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "فرع من بند 4: التوكيلات مطلوبة من جميع المؤسسين في الشركات المساهمة، وعدد المؤسسين لا يقل عن ثلاثة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*4\\-صورة\\s+توكيلات\\s+\\(الاطلاع\\s+علي\\s+الأصل\\)\\s+في\\s+حالة(?=[\\s\\S]*ما\\s+إذا\\s+تم)")), name = "الشهر العقاري", where = "مكتب الشهر العقاري", how = "بند 4: صورة التوكيلات مع الاطلاع على الأصل لو التأسيس عن طريق وكيل.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*15\\-في\\s+حالة\\s+تأسيس\\s+شركة\\s+أموال\\s+أو\\s+أكثر(?=[\\s\\S]*عن\\s+طريق\\s+انقسام)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "بند 15: مستندات انقسام شركة قائمة (قرار رئيس الهيئة بالتقسيم، تقرير تقييم الحصة العينية، السجل التجاري المؤشر بالانقسام، محاضر الجمعية العامة غير العادية، ومشروع عقد التقسيم المعتمد).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*9\\-تحديد\\s+اسم\\s+وعنوان\\s+المستشار\\s+القانوني\\s+للشركة\\s+على(?=[\\s\\S]*ألا\\s+تقل\\s+درجة)")), name = "الشركة — بيانات المستشار القانوني", where = "من الشركة نفسها", how = "بند 9: تحديد اسم وعنوان المستشار القانوني للشركة، بشرط ألا تقل درجة القيد عن محام استئناف.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*محضر\\s+اجتماع\\s+جماعة\\s+الشركاء\\s+المتضمن\\s+موافقة\\s+الشركاء(?=[\\s\\S]*علي\\s+تغيير\\s+الشكل)")), name = "الشركة — جمعية الشركاء", where = "من الشركة نفسها", how = "من مستندات تغيير الشكل القانوني (بند 14): محضر جماعة الشركاء بموافقة الشركاء على تغيير الشكل القانوني قبل التقييم.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*3\\-\\s+شهادة\\s+من\\s+شركة\\s+مصر\\s+المقاصة\\s+والايداع(?=[\\s\\S]*والحفظ\\s+المركزى\\s+تفيد)")), name = "شركة مصر للمقاصة والإيداع والحفظ المركزي", where = "من شركة مصر للمقاصة", how = "بند 3: شهادة تفيد إنهاء إجراءات تكويد المساهمين.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*5\\-صور\\s+إثبات\\s+الشخصية\\s+\\(سارية\\s+واضحة\\)\\s+للمؤسسين\\s+أو(?=[\\s\\S]*الشركاء\\s+:\\s+\\(مع)")), name = "مصلحة الأحوال المدنية / الجوازات — وزارة الداخلية", where = "مع المؤسسين أو الشركاء", how = "بند 5: صور إثبات شخصية سارية وواضحة للمؤسسين أو الشركاء (رقم قومي للمصريين، وجوازات سفر للأجانب).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*عقد\\s+تكوين\\s+شركة\\s+الأشخاص\\s+وملخصه\\s+وكذلك\\s+كافة(?=[\\s\\S]*عقود\\s+التعديلات\\s+اللاحقة)")), name = "المحكمة المختصة (شهر العقود)", where = "بعد الشهر", how = "من مستندات تغيير الشكل القانوني: عقد تكوين شركة الأشخاص وملخصه وكل عقود التعديلات اللاحقة وملخصاتها مشهرة من المحكمة قانونًا.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*وفي\\s+حالة\\s+رغبة\\s+الشركاء\\s+في\\s+إضافة\\s+حصة(?=[\\s\\S]*نقدية\\s+فيلزم\\s+تقديم)")), name = "بنك", where = "من البنك", how = "من مستندات تغيير الشكل القانوني: لو الشركاء عايزين يضيفوا حصة نقدية، شهادة بنكية بإيداع 10% من الحصة النقدية.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*تمهيد\\s+يتضمن\\s+تاريخ\\s+الشركة\\s+من\\s+بداية\\s+عقد(?=[\\s\\S]*تكوينها\\s+مرورا\\s+بالتعديلات)")), name = "الشركة", where = "من الشركة نفسها", how = "من مستندات تغيير الشكل القانوني: تمهيد بتاريخ الشركة من عقد التكوين والتعديلات لحد محضر جماعة الشركاء، على CD.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*تقرير\\s+تقييم\\s+الحصة\\s+العينية\\s+\\(\\s+صافي\\s+أصول(?=[\\s\\S]*وخصوم\\s+شركة\\s+الأشخاص)")), name = "اللجنة المشكلة بقرار رئيس الهيئة العامة للاستثمار", where = "بتتحدد بقرار الهيئة", how = "من مستندات تغيير الشكل القانوني: تقرير تقييم الحصة العينية (صافي أصول وخصوم شركة الأشخاص) من اللجنة المشكلة بقرار رئيس الهيئة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*في\\s+حالة\\s+منطقة\\s+حرة\\s+عامة\\s+:\\s+استيفاء(?=[\\s\\S]*موافقة\\s+الهيئة\\s+قبل)")), name = "مجلس إدارة المنطقة الحرة", where = "من مجلس إدارة المنطقة الحرة المزمع إقامة المشروع بها", how = "بند 13: في حالة منطقة حرة عامة، استيفاء موافقة الهيئة قبل التأسيس، والموافقة تصدر من مجلس إدارة المنطقة الحرة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*11\\-موافقة\\s+الجهة\\s+المختصة\\s+إذا\\s+كانت\\s+أي\\s+من(?=[\\s\\S]*أغراض\\s+الشركة\\s+تستوجب)")), name = "الجهة المختصة حسب نشاط الشركة", where = "من الجهة المختصة", how = "بند 11: موافقة مسبقة من الجهة المختصة لو أي من أغراض الشركة بيستوجب موافقة خاصة بمقتضى القوانين المعمول بها.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*في\\s+حالة\\s+شركات\\s+المساهمة\\/التوصية\\s+بالأسهم\\s+:\\s+يقدم(?=[\\s\\S]*أصل\\s+تقرير\\s+اللجنة)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "فرع من بند 12: أصل تقرير اللجنة المشكلة من الهيئة بتقييم الحصة العينية لشركات المساهمة/التوصية بالأسهم.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*13\\-في\\s+حالة\\s+تأسيس\\s+شركة\\s+للعمل\\s+بنظام\\s+المناطق(?=[\\s\\S]*الحرة\\s+وفقا\\s+لأحكام)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "بند 13: شركات المناطق الحرة بتطلب نفس المستندات السابقة + موافقة الهيئة (منطقة حرة عامة) أو موافقة مجلس الوزراء (منطقة حرة خاصة).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*يكون\\s+التوكيل\\s+منصوص\\s+فيه\\s+على\\s+تأسيس\\s+الشركات(?=[\\s\\S]*والتوقيع\\s+علي\\s+عقود)")), name = "الشهر العقاري", where = "مكتب الشهر العقاري", how = "فرع من بند 4: التوكيل لازم ينص على تأسيس الشركات والتوقيع على عقود التأسيس أمام الشهر العقاري، ولو الوكيل أحد الشركاء تُذكر عبارة «التعاقد مع النفس والغير في تأسيس الشركات».", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*محضر\\s+اجتماع\\s+جماعة\\s+الشركاء\\s+المتضمن\\s+موافقة\\s+الشركاء(?=[\\s\\S]*علي\\s+قيمة\\s+ناتج)")), name = "الشركة — جمعية الشركاء", where = "من الشركة نفسها", how = "من مستندات تغيير الشكل القانوني: محضر جماعة الشركاء بموافقة الشركاء على قيمة ناتج التقييم وعلى البنود الأساسية للشركة بعد التحول.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*14\\-في\\s+حالة\\s+تأسيس\\s+شركة\\s+أموال\\s+ناتجة\\s+عن(?=[\\s\\S]*تغيير\\s+الشكل\\s+القانوني)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "بند 14: تغيير الشكل القانوني من شركة أشخاص لشركة أموال بيتطلب نفس المستندات + مستندات إضافية (تقييم الحصة العينية، عقد التكوين مشهر، محاضر جماعة الشركاء، شهادة بنكية عند إضافة حصة نقدية، تمهيد على CD، وسجل تجاري حديث).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*6\\-\\s+أصل\\s+مستخرج\\s+رسمي\\s+من\\s+سجل\\s+المحاسبين(?=[\\s\\S]*والمراجعين\\s+موجه\\s+لهيئة)")), name = "سجل المحاسبين والمراجعين", where = "من السجل", how = "بند 6: أصل مستخرج رسمي من السجل موجه لهيئة الاستثمار بما يفيد أحقية مراقب حسابات الشركة، أو أصل إقرار قبول التعيين لو قدم الشهادة قبل كده.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*2\\-\\s+شهادة\\s+بنكية\\s+بإيداع\\s+10%\\s+على\\s+الأقل(?=[\\s\\S]*من\\s+قيمة\\s+رأس)")), name = "بنك", where = "من البنك", how = "بند 2: شهادة بنكية بإيداع 10% على الأقل من قيمة رأس المال المصدر، ويستكمل لـ25% خلال 3 أشهر و100% خلال 5 سنين، وبحد أدنى لرأس المال المصدر 250 ألف جنيه.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*جواز\\s+السفر\\s+للأجنبي(?!\\s*\\()")), name = "الإدارة العامة للجوازات والهجرة والجنسية — وزارة الداخلية", where = "أقسام الجوازات أو مركز خدمات مصر", how = "بند 8: صور إثبات شخصية المؤسس سارية وواضحة بعد الاطلاع على الأصل (رقم قومي للمصري، وجواز سفر للأجنبي).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*13\\-\\s+في\\s+حالة\\s+وجود\\s+حصة\\s+عينية\\s+عند(?=[\\s\\S]*التأسيس\\s+:)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "بند 13: في حالة وجود حصة عينية عند التأسيس، تقرير تقييم الحصة العينية من أهل الخبرة من أصحاب المهن المنظمة بقانون بحسب طبيعة كل حصة، وإقرار المؤسس بالموافقة على صحة التقييم.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*9\\-\\s+صور\\s+إثبات\\s+الشخصية\\s+للوكيل\\s+\\(سارية\\s+واضحة\\)(?=[\\s\\S]*بعد\\s+الاطلاع\\s+علي)")), name = "مصلحة الأحوال المدنية / الجوازات — وزارة الداخلية", where = "مع الوكيل نفسه", how = "بند 9: صور إثبات شخصية للوكيل سارية وواضحة بعد الاطلاع على الأصل (رقم قومي للمصري، وجواز سفر بإقامة سارية للأجنبي).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*مستخرج\\s+حديث\\s+من\\s+السجل\\s+التجاري\\s+للشخص\\s+الاعتباري(?=[\\s\\S]*\\(الاطلاع\\s+علي\\s+الأصل\\))")), name = "مصلحة الأحوال المدنية / هيئة الاستثمار", where = "من السجل التجاري أو من الهيئة", how = "بند 3: لو الشخص الاعتباري هو اللي بيؤسس شركة الشخص الواحد، مطلوب مستخرج حديث من السجل التجاري للشخص الاعتباري مع الاطلاع على الأصل، ومعاه توكيل من الممثل القانوني.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*8\\-\\s+صور\\s+إثبات\\s+الشخصية\\s+للمؤسس\\s+\\(سارية\\s+واضحة\\)(?=[\\s\\S]*بعد\\s+الإطلاع\\s+علي)")), name = "مصلحة الأحوال المدنية / الجوازات — وزارة الداخلية", where = "مع المؤسس نفسه", how = "بند 8: صور إثبات شخصية للمؤسس سارية وواضحة بعد الاطلاع على الأصل (رقم قومي للمصري، وجواز سفر للأجنبي).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*2\\-\\s+شهادة\\s+بنكية\\s+بإيداع\\s+كامل\\s+رأس\\s+المال(?=[\\s\\S]*،\\s+و\\s+يراعي)")), name = "بنك", where = "من البنك", how = "بند 2: شهادة بنكية بإيداع كامل رأس المال، وألا يقل رأس المال عن ألف جنيه مصري.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*6\\-\\s+نماذج\\s+التعريف\\s+بالمستثمر\\s+عن\\s+صاحب\\s+الشركة(?=[\\s\\S]*أو\\s+المدير\\s+الأجنبي)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "بند 6: نماذج التعريف بالمستثمر عن صاحب الشركة أو المدير الأجنبي كمستند + صورتها على CD.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*11\\-\\s+تحديد\\s+اسم\\s+وعنوان\\s+المستشار\\s+القانوني\\s+للشركة(?=[\\s\\S]*على\\s+ألا\\s+تقل)")), name = "الشركة — بيانات المستشار القانوني", where = "من الشركة نفسها", how = "بند 11: تحديد اسم وعنوان المستشار القانوني للشركة، بشرط ألا تقل درجة القيد عن محام استئناف.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*3\\-\\s+في\\s+حالة\\s+قيام\\s+الشخص\\s+الاعتباري\\s+بتأسيس(?=[\\s\\S]*شركة\\s+الشخص\\s+الواحد)")), name = "الشهر العقاري / السجل التجاري", where = "من مكتب الشهر العقاري أو السجل التجاري", how = "بند 3: في حالة قيام الشخص الاعتباري بتأسيس شركة الشخص الواحد: توكيل من الممثل القانوني للشخص الاعتباري، ومستخرج حديث من السجل التجاري للشخص الاعتباري مع الاطلاع على الأصل.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*استيفاء\\s+موافقة\\s+الهيئة\\s+قبل\\s+التأسيس\\s+وتصدر\\s+الموافقة(?=[\\s\\S]*من\\s+مجلس\\s+إدارة)")), name = "مجلس إدارة المنطقة الحرة", where = "من مجلس إدارة المنطقة الحرة المزمع إقامة المشروع بها", how = "بند 14: لشركة الشخص الواحد اللي هتعمل بنظام المناطق الحرة العامة، استيفاء موافقة الهيئة قبل التأسيس، والموافقة تصدر من مجلس إدارة المنطقة الحرة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*4\\-\\s+إذا\\s+كان\\s+مؤسس\\s+الشركة\\s+أحد\\s+أشخاص(?=[\\s\\S]*القانون\\s+العام\\s+يجب)")), name = "رئيس مجلس الوزراء أو الوزير المختص", where = "بقرار من رئيس الوزراء أو الوزير المختص", how = "بند 4: لو مؤسس الشركة أحد أشخاص القانون العام، لازم موافقة رئيس مجلس الوزراء أو الوزير المختص بحسب الأحوال.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*12\\-\\s+موافقة\\s+الجهة\\s+المختصة\\s+إذا\\s+كانت\\s+أي(?=[\\s\\S]*من\\s+أغراض\\s+الشركة)")), name = "الجهة المختصة حسب نشاط الشركة", where = "من الجهة المختصة", how = "بند 12: موافقة مسبقة من الجهة المختصة لو أي من أغراض الشركة بيستوجب موافقة خاصة بمقتضى القوانين المعمول بها.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*تقديم\\s+تقرير\\s+تقييم\\s+الحصة\\s+العينية\\s+من\\s+أهل(?=[\\s\\S]*الخبرة\\s+من\\s+أصحاب)")), name = "أهل الخبرة من أصحاب المهن المنظمة بقانون", where = "من الخبير/الجهة المنظمة للمهنة", how = "بند 13: تقرير تقييم الحصة العينية من أهل الخبرة من أصحاب المهن المنظمة بقانون بحسب طبيعة كل حصة، وإقرار المؤسس بالموافقة على صحة التقييم.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*5\\-\\s+توكيل\\s+بتأسيس\\s+شركة\\s+الشخص\\s+الواحد\\s+،(?=[\\s\\S]*سواء\\s+كان\\s+المؤسس)")), name = "الشهر العقاري", where = "مكتب الشهر العقاري", how = "بند 5: توكيل بتأسيس شركة الشخص الواحد سواء المؤسس شخص اعتباري أو طبيعي، ومنصوص فيه على تأسيس الشركات والتوقيع على عقود التأسيس أمام الشهر العقاري.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*14\\-\\s+في\\s+حالة\\s+تأسيس\\s+شركة\\s+الشخص\\s+الواحد(?=[\\s\\S]*للعمل\\s+بنظام\\s+المناطق)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "بند 14: شركة الشخص الواحد للعمل بنظام المناطق الحرة العامة بتطلب نفس المستندات السابقة + استيفاء موافقة الهيئة قبل التأسيس من مجلس إدارة المنطقة الحرة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*للمنشأة\\s+الفردية:\\s+موافقة\\s+النشاط\\s+إن\\s+كان\\s+يتطلب(?=[\\s\\S]*موافقة\\s+مسبقة،\\s+وتقييم)")), name = "سجل المحاسبين والمراجعين", where = "من السجل", how = "بند 7: أصل مستخرج رسمي من السجل موجه لهيئة الاستثمار بأحقية مراقب حسابات الشركة، أو أصل إقرار قبول التعيين لو سبق تقديم الشهادة للهيئة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*7\\-\\s+أصل\\s+مستخرج\\s+رسمي\\s+من\\s+سجل\\s+المحاسبين(?=[\\s\\S]*والمراجعين\\s+موجه\\s+لهيئة)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "قائمة المنشأة الفردية على بوابة الهيئة: موافقة الجهة المختصة لو النشاط بيستوجب موافقة مسبقة (بند 5)، وتقرير تقييم الحصة العينية من أهل الخبرة لو فيه حصة عينية (بند 6)، وموافقة الهيئة ومجلس إدارة المنطقة الحرة لو المشروع في منطقة حرة عامة (بند 7).", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=1", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*شركات\\s+الأموال\\s+ص\\s+5\\-6\\s+وشركات\\s+الأشخاص\\s+ص(?=[\\s\\S]*10\\-11\\s+لهما\\s+قوائم)")), name = "الهيئة العامة للاستثمار والمناطق الحرة — مركز خدمات المستثمرين", where = "فرع الهيئة / مركز خدمات المستثمرين، أو أونلاين من بوابة الهيئة (portal.gafi.gov.eg)", how = "شركات الأموال وشركات الأشخاص لكل شكل قائمة مستندات مستقلة على بوابة الهيئة (مساهمة DSID=6، ذات مسئولية محدودة DSID=4، شركات أشخاص DSID=5). وشهادة إيداع النسبة خاصة بالمساهمة/التوصية بالأسهم: 10% على الأقل من رأس المال المصدر وتستكمل لـ25% في 3 أشهر و100% في 5 سنين.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=6", readAt = "2026-12-19"),
        PaperAuthority(match = listOf(Regex("^\\s*للشخص\\s+الواحد:\\s+أصل\\s+مستخرج\\s+رسمي\\s+من\\s+سجل(?=[\\s\\S]*المحاسبين\\s+والمراجعين\\s+موجه)")), name = "سجل المحاسبين والمراجعين", where = "من السجل", how = "بند 7 في قائمة شركة الشخص الواحد: أصل مستخرج رسمي من السجل موجه للهيئة، أو أصل إقرار قبول التعيين لو سبق تقديمه للهيئة.", url = "https://portal.gafi.gov.eg/services/eServices/departmentService?DSID=7", readAt = "2026-12-19"),
    )

    // ---- Papers we searched for and did not find published -------------------------------------------
    val LOOKED: List<PaperLooked> = listOf(
        PaperLooked(match = listOf(Regex("شهادة الفحص الفني"), Regex("نتيجة الفحص")), checkedAt = "2026-12-19", reason = "الفحص مذكور جوه شروط تجديد الرخصة، ومفيش صفحة بتنشر الشهادة نفسها."),
        PaperLooked(match = listOf(Regex("لوحات معدنية")), checkedAt = "2026-12-19", reason = "اللوحات بتتصرف مع الترخيص، ومفيش صفحة بتنشر إجراء البدل لوحده."),
        PaperLooked(match = listOf(Regex("اشتراك غاز"), Regex("عقد غاز"), Regex("غاز طبيعي")), checkedAt = "2026-12-19", reason = "موقع الشركة الرسمي مفيهوش صفحة بتنشر مستند الاشتراك أو شروطه."),
        PaperLooked(match = listOf(Regex("فاتورة غاز"), Regex("إيصال غاز")), checkedAt = "2026-12-19", reason = "موقع الشركة الرسمي مفيهوش صفحة بتنشر الفاتورة كمستند أو إجراء استخراجها."),
        PaperLooked(match = listOf(Regex("تغيير المشترك"), Regex("نقل ملكية عداد")), checkedAt = "2026-12-19", reason = "صفحة الخدمات على منصة الكهرباء الرسمية بتُبنى بـJavaScript ومقدرناش نقرا منها قائمة منشورة، ومفيش صفحة تانية اتأكدنا منها."),
        PaperLooked(match = listOf(Regex("^\\s*مستندات\\s+حذف\\s+فرد\\s+بسبب\\s+الوفاة\\s+أو\\s+سبب(?=[\\s\\S]*آخر\\s+تختلف\\s+بالحالة)")), checkedAt = "2026-12-19", reason = "خدمات التموين المنشورة على مصر الرقمية هي: بدل تالف/فاقد، نقل بين المحافظات، ضم أفراد، فصل نفسي، تفعيل، استمارة تحديث بيانات؛ مفيش خدمة حذف فرد من البطاقة، وموقع الوزارة ينشر دورة البطاقة الجديدة والبدل فقط، فمفيش قائمة مستندات منشورة لحذف فرد بسبب الوفاة أو غيره."),
        PaperLooked(match = listOf(Regex("^\\s*قائمة\\s+الحضور\\s+وشرط\\s+محضر\\s+الفقد\\s+غير\\s+متحققين؛(?=[\\s\\S]*لا\\s+نعمم\\s+قائمة)")), checkedAt = "2026-12-19", reason = "مصر الرقمية: قسم المستندات «لا يوجد»؛ وموقع الوزارة يذكر الإبلاغ على 19765 أو مركز الخدمة عند الفقد أو السرقة، ومفيش قائمة مستندات حضور أو شرط محضر فقد منشور."),
        PaperLooked(match = listOf(Regex("^\\s*قائمة\\s+الرخصة\\s+المنتهية\\s+من\\s+فترة\\s+وإجراءاتها\\s+الحالية(?=[\\s\\S]*غير\\s+متحققة؛\\s+لا)")), checkedAt = "2026-12-19", reason = "صفحة وزارة العمل وصفحات المرور الرسمية بتنشر شروط التجديد العادي وبدل الرخصة، ومفيش صفحة خدمة رسمية منشورة للرخصة المنتهية من فترة وإجراءاتها."),
        PaperLooked(match = listOf(Regex("^\\s*قائمة\\s+مستندات\\s+تجديد\\s+الرخصة\\s+المهنية\\s+الحالية\\s+غير(?=[\\s\\S]*متحققة؛\\s+قائمة\\s+إصدار)")), checkedAt = "2026-12-19", reason = "صفحات المرور الرسمية بتنشر رخصة القيادة الخاصة ومستنداتها وبدلها، ومفيش صفحة منشورة لمستندات تجديد الرخصة المهنية."),
        PaperLooked(match = listOf(Regex("^\\s*المرفقات\\s+بتتحدد\\s+حسب\\s+الخدمة\\s+وموقف\\s+الطلب\\s+على(?=[\\s\\S]*موقع\\s+الجهة؛\\s+لم)")), checkedAt = "2026-12-19", reason = "مفيش صفحة خدمة رسمية منشورة لشهادة الموقف من التجنيد بمستنداتها؛ اللي ظهر في البحث مواقع إخبارية ومواقع غير رسمية بس، وصفحة وزارة العمل بتنشر «الموقف من التجنيد (الأصل للاطلاع)» كمستند مطلوب منها مش كمستند بيتطلع."),
        PaperLooked(match = listOf(Regex("^\\s*اسأل\\s+الجهة\\s+الأجنبية\\s+أو\\s+السفارة\\s+عن\\s+نوع(?=[\\s\\S]*الصحيفة\\s+واللغة\\s+والتصديقات)")), checkedAt = "2026-12-19", reason = "صفحة صحيفة الحالة الجنائية المميكنة على مصر الرقمية بتنشر شروط الإصدار والاستلام داخل مصر فقط (بطاقة الرقم القومي والبصمات والاستلام من البريد)، ومفيش صفحة رسمية بتنشر نوع الصحيفة واللغة والتصديقات المطلوبة للجهات الأجنبية."),
        PaperLooked(match = listOf(Regex("^\\s*الجواز\\s+الحالي\\s+والمستند\\s+الدال\\s+على\\s+التغيير:\\s+راجع(?=[\\s\\S]*الجهة\\s+في\\s+المطلوب)")), checkedAt = "2026-12-19", reason = "صفحة جواز السفر بمركز خدمات مصر بتنشر «جواز سفر سابق إن وجد» ضمن أوراق التجديد، ومفيش قائمة منشورة لتغيير البيانات أو المستند الدال على التغيير."),
        PaperLooked(match = listOf(Regex("^\\s*قائمة\\s+مستندات\\s+التصحيح\\s+الحالية\\s+غير\\s+متحققة؛\\s+حدد(?=[\\s\\S]*البيان\\s+الخطأ\\s+وما)")), checkedAt = "2026-12-19", reason = "قطاع الأحوال المدنية بينشر إن تصحيح البيانات بيحتاج «المستندات الدالة على التغيير» من غير قائمة محددة، والأسئلة الشائعة بتقول الخدمة مش أونلاين وبتتطلب تقديم مستندات للسجل المدني؛ فمفيش قائمة مستندات تصحيح منشورة."),
        PaperLooked(match = listOf(Regex("^\\s*تحدد\\s+اللياقة\\s+بمعرفة\\s+القومسيون\\s+الطبي\\s+المختص،\\s+مع(?=[\\s\\S]*تحديد\\s+الموقف\\s+التجنيدي)")), checkedAt = "2026-12-19", reason = "القومسيون الطبي منشور في صفحة رخصة القيادة لذوي الاحتياجات الخاصة فقط؛ وصفحة الرخصة الخاصة (الإسكندرية) بتنشر شهادتين طبيتين (باطني وعيون) وشهادة تعليم أو محو أمية، ومفيش صفحة رسمية منشورة بتجمع القومسيون الطبي + الموقف التجنيدي + صحيفة حالة جنائية كشروط للرخصة الخاصة."),
        PaperLooked(match = listOf(Regex("^\\s*قائمة\\s+مستندات\\s+التبليغ\\s+عن\\s+واقعة\\s+الوفاة\\s+وتصريح(?=[\\s\\S]*الدفن\\s+الحالية\\s+غير)")), checkedAt = "2026-12-19", reason = "قطاع الأحوال المدنية ينشر إجراء التبليغ عن الوفاة (مكتب الصحة في الجهة اللي حدثت فيها الوفاة خلال 24 ساعة، بنموذج مجاني من نسختين) لكن مفيش قائمة مستندات منشورة ولا متطلبات منشورة لتصريح الدفن."),
        PaperLooked(match = listOf(Regex("^\\s*لتوثيق\\s+أو\\s+تسجيل\\s+واقعة\\s+طلاق\\s+جديدة:\\s+المستندات(?=[\\s\\S]*والجهة\\s+والإجراء\\s+الحالي)")), checkedAt = "2026-12-19", reason = "مفيش صفحة خدمة رسمية منشورة لتوثيق أو تسجيل واقعة طلاق جديدة ومستنداتها؛ مصر الرقمية بتنشر استخراج نسخة/مستخرج وثيقة الطلاق بس، ومركز خدمات مصر بينشر إصدار وثيقة طلاق مميكنة بمستند «بطاقة المواطن»."),
        PaperLooked(match = listOf(Regex("^\\s*موافقة\\s+جهة\\s+العمل\\s+للحكومة\\s+أو\\s+القطاع\\s+العام؛(?=[\\s\\S]*وإثبات\\s+عضوية\\s+نقابة)")), checkedAt = "2026-12-19", reason = "الشروط دي منشورة في مستندات بطاقة الرقم القومي على موقع قطاع الأحوال المدنية (اعتماد الاستمارة من جهة العمل للوظائف الحكومية، واعتماد المهنة من النقابة المختصة، وخطاب التأمينات للعاملين بالإدارة الخاص)، ومش منشورة كشرط لرخصة القيادة الخاصة في أي صفحة مرور رسمية. الورقة دي أصلها من مستندات استمارة بطاقة الرقم القومي (أول مرة) على موقع قطاع الأحوال المدنية، فلازم تتحوّل لخدمة id-card (بطاقة الرقم القومي)."),
        PaperLooked(match = listOf(Regex("^\\s*قائمة\\s+مستندات\\s+التسجيل\\s+المتأخر\\s+الحالية\\s+غير\\s+متحققة؛(?=[\\s\\S]*تتوقف\\s+على\\s+مدة)")), checkedAt = "2026-12-19", reason = "قطاع الأحوال المدنية بيدرج خدمة «فحص طلب قيد ساقط الميلاد ومتابعة استيفاء الأوراق» لكن من غير قائمة مستندات منشورة، ومصر الرقمية بتنشر الأول المميكن والنسخة بس."),
        PaperLooked(match = listOf(Regex("^\\s*قائمة\\s+مستندات\\s+توثيق\\s+واقعة\\s+زواج\\s+جديدة\\s+الحالية(?=[\\s\\S]*غير\\s+متحققة؛\\s+تختلف)")), checkedAt = "2026-12-19", reason = "مفيش صفحة خدمة رسمية منشورة لتوثيق واقعة زواج جديدة ومستنداتها؛ مصر الرقمية بتنشر استخراج القسيمة المميكنة المطبوعة سابقًا بس، ومركز خدمات مصر بينشر إصدار وثيقة زواج مميكنة بمستند «بطاقة المواطن»."),
    )

    /** The published tariff of a service in its own channels, or null when the service is not in the table at all. */
    fun feeRows(serviceId: String): List<PaperFee>? = FEES[serviceId]

    /** The first issued rule that fits, skipping the service that is asking: a service never issues its own paper. */
    private fun issuedRule(line: String, currentServiceId: String): PaperRule? =
        RULES.firstOrNull { rule ->
            rule.kind == "issued" && rule.serviceId != currentServiceId &&
                (rule.not == null || !rule.not.containsMatchIn(line)) && rule.match.containsMatchIn(line)
        }

    /** The authority a paper is issued by, when one was read on its own page. */
    fun authority(text: String): PaperAuthority? =
        if (text.isBlank()) null else AUTHORITIES.firstOrNull { row -> row.match.any { it.containsMatchIn(text) } }

    /** A paper we searched for and did not find published. */
    fun looked(text: String): PaperLooked? =
        if (text.isBlank()) null else LOOKED.firstOrNull { row -> row.match.any { it.containsMatchIn(text) } }

    /**
     * Which kind of thing the row is, in the web table's order: the issued rule first, then the authority, then a
     * recorded search, then the kinds that are not documents at all. Anything the tables cannot place stays unknown
     * and the page keeps saying it has no published source.
     */
    fun classify(text: String, currentServiceId: String = ""): PaperKind {
        if (text.isBlank()) return PaperKind("unknown", null, null, null)
        val document = issuedRule(text, currentServiceId)
        val authority = authority(text)
        val looked = looked(text)
        if (COPY_PREFIX.containsMatchIn(text)) {
            return PaperKind("copy", document?.serviceId, if (document == null) authority else null, null)
        }
        if (document != null) return PaperKind("issued", document.serviceId, null, null)
        if (authority != null) return PaperKind("issued", null, authority, null)
        if (looked != null) return PaperKind("unknown", null, null, looked)
        for (rule in RULES) {
            if (rule.kind == "issued") continue
            if (rule.not?.containsMatchIn(text) == true) continue
            if (rule.match.containsMatchIn(text)) return PaperKind(rule.kind, null, null, null)
        }
        return PaperKind("unknown", null, null, null)
    }

    /** The issuing service of a paper, or null. Kept for the call sites that only need the id. */
    fun issuerId(text: String, currentServiceId: String): String? =
        classify(text, currentServiceId).serviceId

    fun of(id: String, name: String, office: String, online: String, steps: List<String>, fees: List<PaperFee>) =
        PaperIssuer(id = id, name = name, office = office.trim(), online = online.trim(), steps = steps, fees = fees)

    fun facts(issuer: PaperIssuer?, authority: PaperAuthority? = null, published: List<PaperFee>? = null): PaperFacts {
        val where = issuer?.office?.takeIf { it.isNotBlank() } ?: authority?.where?.takeIf { it.isNotBlank() } ?: authority?.name.orEmpty()
        val online = issuer?.online?.takeIf { it.isNotBlank() } ?: authority?.how.orEmpty()
        val steps = issuer?.steps.orEmpty()
        // A published table wins over the catalogue's own rows: the table keeps each figure in the channel its page
        // prints it for, and a service the authority prices nowhere is in the table with no rows at all — which is
        // the answer «مفيش رسم منشور», not a reason to fall back to a figure from somewhere else.
        val fees = when {
            published != null -> published
            issuer != null -> issuer.fees
            authority != null && !authority.fee.isNullOrBlank() -> listOf(PaperFee(AUTHORITY_FEE_LABEL, authority.fee, ""))
            else -> emptyList()
        }
        return PaperFacts(
            where = where,
            online = online,
            steps = steps,
            fees = fees,
            gapWhere = where.isBlank(),
            gapHow = online.isBlank() && steps.isEmpty(),
            gapFee = fees.isEmpty(),
        )
    }

    // Said when the catalogue holds no issuing record for the paper. The wording stays inside what is known: the
    // app has no published source for this paper, and the authority that asks for it is where the reader should look.
    const val WHERE_UNKNOWN = "مفيش عندنا مصدر منشور لمكان استخراج الورقة دي؛ اسأل الجهة اللي بتطلبها."
    const val HOW_UNKNOWN = "مفيش خطوات منشورة عندنا لاستخراج الورقة دي؛ اسأل الجهة اللي بتطلبها."
    const val FEE_UNKNOWN = "مفيش رسم منشور عندنا للورقة دي؛ اسأل الجهة اللي بتطلبها."
    const val AUTHORITY_FEE_LABEL = "الرسوم على صفحة الجهة"

    // What a row that is not an issued document says instead of a source it does not have. Each kind is a
    // different fact and each gets its own sentence.
    const val COPY_LINE = "الورقة دي صورة من مستند معاك؛ صوّر الأصل اللي في إيدك."
    const val SELF_LINE = "الورقة دي بتتجهز منك (صور أو استمارة)، مفيش جهة بتصدرها."
    const val DATA_LINE = "ده مش ورق بيتقدم، دي بيانات بتتكتب في الطلب نفسه."
    const val NOTE_LINE = "السطر ده ملاحظة على الخدمة، مش ورقة مطلوبة منك."
    const val ORIGINAL_LINE = "الأصل بيتطلع من: "
    const val LOOKED_LINE = "دوّرنا على الجهة اللي بتصدر الورقة دي في {date}، ومفيش صفحة رسمية بتنشرها: {reason}"

    /** The route the checklist row pushes: service id, the case it belongs to (empty when none), and the row. */
    fun route(serviceId: String, caseId: String?, index: Int) = "paper:$serviceId|${caseId ?: ""}|$index"

    /** A route back into its three parts, or null when the route is not a paper route. */
    fun parseRoute(route: String?): Triple<String, String?, Int>? {
        val body = route?.takeIf { it.startsWith("paper:") }?.removePrefix("paper:") ?: return null
        val parts = body.split("|")
        if (parts.size != 3) return null
        val index = parts[2].toIntOrNull() ?: return null
        return Triple(parts[0], parts[1].ifBlank { null }, index)
    }
}
