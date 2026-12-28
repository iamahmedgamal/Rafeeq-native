package eg.rafeeq.app.assistant

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

/*
 * i18n-exempt: matching-data — the Regex patterns and synonym lists in this
 * file match the user's own question in Arabic or English; they are input
 * vocabulary, not UI copy, and must never be wrapped in tr() or counted as
 * untranslated strings. Translating a pattern would stop it matching the
 * Arabic question it exists for. The answer sentences below are UI copy and
 * stay in tr() / say() as they are — this exemption covers patterns only.
 * Guard: scripts/pre-push-check.py section 6.
 */

/** Directory rows the offline answer reads. The data source (assets) is plugged in by the caller; tests pass the legacy JS data. */
data class ServiceBrief(val id: String, val name: String, val checkedAt: String? = null, val unresolvedFields: List<String> = emptyList(), val link: String? = null)
data class AssistantData(
    val emergency: List<Pair<String, String>>, val services: List<ServiceBrief>,
    val metroNames: List<String>, val busRoutes: List<String>, val schoolNames: List<String>,
)

/** Port of utils/assistantGuidance.js. `health` is HEALTH_FEATURES. The app forces lang 'ar', but the English branches are kept because the JS picks English from a Latin-only question. */
object AssistantGuidance {
    fun normalize(value: String?): String = (value ?: "").lowercase(java.util.Locale.ROOT)
        .replace(Regex("[أإآ]"), "ا").replace("ة", "ه").replace("ى", "ي")
        .replace(Regex("[\u064B-\u0652]"), "").trim()

    private val LONG_DIGITS = Regex("[0-9\u0660-\u0669\u06F0-\u06F9][0-9\u0660-\u0669\u06F0-\u06F9 .-]{9,}[0-9\u0660-\u0669\u06F0-\u06F9]")
    private val EMAIL = Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
    fun maskPrivateQuestion(value: String?): String = (value ?: "").replace(LONG_DIGITS, "[رقم محجوب]").replace(EMAIL, "[بريد محجوب]")

    private val EMERGENCY = Regex("طوارئ|اسعاف|نجده|مطافي|حريق|emergency|ambulance")
    /**
     * Pattern to the corpus rows it can mean, best first. The national-ID row's real id is "id-card" (there is no "id"),
     * and a question about a card has to reach the right card: «بطاقة التموين» and «البطاقة الضريبية» both contain
     * «بطاقة», so their narrower patterns are tested before the general one instead of being answered with the ID card.
     */
    private val SERVICE_IDS = listOf(
        listOf("ration-card", "ration-card-service") to Regex("تموين|ration"),
        listOf("tax-card", "tax-card-extract") to Regex("ضريب|tax card"),
        // A lost or damaged card has its own row, and it is the answer to «بطاقتي ضاعت», not the first-issue row.
        listOf("id-lost") to Regex("فاقد|تالف|ضاعت|ضاع|فقدت|مفقود|اتسرق|مسروق|lost|damaged"),
        listOf("id-card", "address-change", "post-services") to Regex("بطاقتي|بطاقه|رقم قومي|سجل مدني|national id"),
        listOf("passport") to Regex("باسبور|جواز سفر|جوازات|passport"),
        listOf("criminal-record") to Regex("(?<!م)فيش|صحيفه الحاله|تشبيه|criminal record"),
        listOf("notary") to Regex("توكيل|شهر عقاري|notary"),
    )
    private val RAMSES = Regex("رمسيس|محطه مصر|الشهداء|ramses")
    private val TRANSIT = Regex("سوبر جيت|جو باص|بلو باص|سفر|train|bus|metro|transit|مواصلات|قطار|مترو")
    private val SCHOOL = Regex("مدرسه|مدارس|مصروفات|school")
    private val DOSE = Regex("جرعه|جرعات|وصفه طبي|dose|dosage|prescription|diagnos", RegexOption.IGNORE_CASE)

    fun serviceFor(value: String, data: AssistantData): ServiceBrief? {
        val q = normalize(value)
        if (DOSE.containsMatchIn(q) || EMERGENCY.containsMatchIn(q)) return null
        val ids = SERVICE_IDS.firstOrNull { it.second.containsMatchIn(q) }?.first ?: return null
        if (ids.first() == "id-lost" && !Regex("بطاق|رقم قومي|national id|identity card").containsMatchIn(q)) return null
        return ids.firstNotNullOfOrNull { id -> data.services.firstOrNull { it.id == id } }
    }

    fun localSmartAnswer(value: String?, data: AssistantData, health: Boolean, lang: String = "ar"): String {
        val q = normalize(value)
        val en = lang == "en" || (Regex("[a-z]", RegexOption.IGNORE_CASE).containsMatchIn(q) && !Regex("[\u0600-\u06ff]").containsMatchIn(q))
        fun say(ar: String, e: String) = if (en) e else ar
        // Web assistantGuidance.js:15-17 - a dose or diagnosis question never gets a directory answer, it
        // points at a doctor or pharmacist. Muse's medical-safety branch, 17 Dec; q is already normalised
        // (ة→ه), so «الجرعة» matches «جرعه».
        if (DOSE.containsMatchIn(q)) {
            return say(ProductsSearchAssistantChrome.tr("اسأل الطبيب أو الصيدلي عن الجرعة والعلاج."), "Ask your doctor or pharmacist about doses or treatments.")
        }
        if (EMERGENCY.containsMatchIn(q)) {
            return say(ProductsSearchAssistantChrome.tr("أهم أرقام الطوارئ في مصر:"), "Emergency contacts in Egypt:") + "\n" + data.emergency.joinToString("\n") { (n, num) -> "• $n: $num" }
        }
        val serviceIds = SERVICE_IDS.firstOrNull { it.second.containsMatchIn(q) }?.first ?: emptyList()
        val service = serviceIds.firstNotNullOfOrNull { id -> data.services.firstOrNull { it.id == id } }
        if (service != null) {
            val date = service.checkedAt?.takeIf { it.isNotEmpty() } ?: say(ProductsSearchAssistantChrome.tr("غير مسجل"), "Unavailable")
            return listOf(
                service.name,
                say(ProductsSearchAssistantChrome.tr("افتح قسم الخدمات الحكومية عشان تراجع الأوراق وطريقة التقديم."), "Open Government services to check the paperwork and application steps."),
                say(ProductsSearchAssistantChrome.tr("تاريخ قراءة الصفحة الرسمية (مش تأكيد لكل بيانات الخدمة)"), "Official page read on (not a check of every field)") + " " + date +
                    (if (service.unresolvedFields.isNotEmpty()) " · " + say(ProductsSearchAssistantChrome.tr("غير محسوم: "), "Unresolved: ") + service.unresolvedFields.joinToString(", ") else ""),
                service.link ?: "",
            ).filter { it.isNotEmpty() }.joinToString("\n")
        }
        if (RAMSES.containsMatchIn(q)) return say(ProductsSearchAssistantChrome.tr("محطة «الشهداء» بتخدم ميدان رمسيس. راجع تفاصيل المسار والتعريفة في قسم المواصلات."), "Al-Shohadaa metro serves Ramses Square. Check the route and fare in Transit.")
        val station = data.metroNames.filter { normalize(it).length > 3 && q.contains(normalize(it)) }
            .maxByOrNull { normalize(it).length }
        if (station != null) return say("محطة «$station» في دليل المترو. افتح المواصلات عشان تحدد البداية والنهاية وتراجع المسار.", "“$station” is in the metro directory. Open Transit to select your origin and destination.")
        val route = data.busRoutes.filter { label ->
            val n = normalize(label)
            n.isNotEmpty() && if (n.all { it.isDigit() }) Regex("(?<![0-9])" + Regex.escape(n) + "(?![0-9])").containsMatchIn(q)
            else q.contains(n)
        }.maxByOrNull { normalize(it).length }
        if (route != null || TRANSIT.containsMatchIn(q)) return say(ProductsSearchAssistantChrome.tr("افتح قسم المواصلات وحدد منين لفين. اتأكد من الميعاد والسعر عند شركة النقل قبل ما تحجز."), "Open Transit and choose your origin and destination. Confirm fares and schedules with the operator before booking.")
        val school = data.schoolNames.filter { normalize(it).length > 5 && q.contains(normalize(it)) }
            .maxByOrNull { normalize(it).length }
        if (school != null || SCHOOL.containsMatchIn(q)) return say(ProductsSearchAssistantChrome.tr("افتح قسم المدارس وابحث باسم المدرسة والمنطقة. راجع المصروفات مع إدارة المدرسة."), "Open Schools and search by name and area. Confirm fees directly with the school.")
        return say(ProductsSearchAssistantChrome.tr("اكتب اسم الخدمة أو نقطة البداية والنهاية. تقدر كمان تستخدم بحث الرئيسية عشان تفتح القسم بنفسك."), "Enter the service name or your origin and destination. You can also open a section from the home search.")
    }
}
