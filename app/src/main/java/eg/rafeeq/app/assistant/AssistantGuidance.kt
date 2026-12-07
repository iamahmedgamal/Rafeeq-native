package eg.rafeeq.app.assistant

/** Directory rows the offline answer reads. The data source (assets) is plugged in by the caller; tests pass the legacy JS data. */
data class ServiceBrief(val id: String, val name: String, val checkedAt: String? = null, val unresolvedFields: List<String> = emptyList(), val link: String? = null)
data class AssistantData(
    val emergency: List<Pair<String, String>>, val services: List<ServiceBrief>,
    val metroNames: List<String>, val busRoutes: List<String>, val schoolNames: List<String>,
)

/** Port of utils/assistantGuidance.js. `health` is HEALTH_FEATURES. The app forces lang 'ar', but the English branches are kept because the JS picks English from a Latin-only question. */
object AssistantGuidance {
    /** Said instead of a neighbouring answer. The sheet offers a retry beside it. */
    const val NO_SAVED = "مش لاقي إجابة محفوظة للسؤال ده. جرّب تسأله بطريقة تانية."
    const val NO_SAVED_EN = "I have no saved answer for that question. Try asking it another way."
    fun normalize(value: String?): String = (value ?: "").lowercase(java.util.Locale.ROOT)
        .replace(Regex("[أإآ]"), "ا").replace("ة", "ه").replace("ى", "ي")
        .replace(Regex("[\u064B-\u0652]"), "").trim()

    private val LONG_DIGITS = Regex("[0-9\u0660-\u0669\u06F0-\u06F9][0-9\u0660-\u0669\u06F0-\u06F9 .-]{9,}[0-9\u0660-\u0669\u06F0-\u06F9]")
    private val EMAIL = Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
    fun maskPrivateQuestion(value: String?): String = (value ?: "").replace(LONG_DIGITS, "[رقم محجوب]").replace(EMAIL, "[بريد محجوب]")

    private val DOSE = Regex("جرعه|جرعات|وصفه طبي|dose|dosage|prescription|diagnos", RegexOption.IGNORE_CASE)
    private val EMERGENCY = Regex("طوارئ|اسعاف|نجده|مطافي|حريق|emergency|ambulance")
    /**
     * Pattern to the corpus rows it can mean, best first. The national-ID row's real id is "id-card" (there is no "id"),
     * and a question about a card has to reach the right card: «بطاقة التموين» and «البطاقة الضريبية» both contain
     * «بطاقة», so their narrower patterns are tested before the general one instead of being answered with the ID card.
     */
    private val SERVICE_IDS = listOf(
        listOf("ration-card", "ration-card-service", "dg-dad3427d") to Regex("تموين|ration"),
        listOf("tax-card", "tax-card-extract") to Regex("ضريب|tax card"),
        // A lost or damaged card has its own row, and it is the answer to «بطاقتي ضاعت», not the first-issue row.
        listOf("id-lost") to Regex("فاقد|تالف|ضاعت|ضاع|فقدت|مفقود|اتسرق|مسروق|lost|damaged"),
        listOf("id-card", "address-change", "post-services") to Regex("بطاقتي|بطاقه|رقم قومي|سجل مدني|national id"),
        listOf("passport") to Regex("باسبور|جواز سفر|جوازات|passport"),
        listOf("criminal-record") to Regex("فيش|صحيفه الحاله|تشبيه|criminal record"),
        listOf("notary") to Regex("توكيل|شهر عقاري|notary"),
    )
    private val RAMSES = Regex("رمسيس|محطه مصر|الشهداء|ramses")
    private val TRANSIT = Regex("سوبر جيت|جو باص|بلو باص|سفر|train|bus|metro|transit|مواصلات|قطار|مترو")
    /**
     * Transit words that are not in [TRANSIT] because they are too common on their own, and the shape of a route question
     * («من … ل…», or the arrow the app's own route rows use). Without these, guarding the station matcher would have
     * stopped answering real route questions that never say «مترو» or «مواصلات»; with them, every question the app
     * answered before still gets the same answer.
     */
    private val TRANSIT_PLACES = Regex("محطه|محطات|اتوبيس|مسار|تعريفه|تذكره|مشوار|رحله")
    private val TRANSIT_ROUTE = Regex("من\\s+\\S+\\s+(الي|ل)|←|→")
    private val SCHOOL = Regex("مدرسه|مدارس|مصروفات|school")
    private val SCHOOL_TOPICS = Regex("حضانه|ابتدائي|اعدادي|ثانوي|تعليم")

    fun localSmartAnswer(value: String?, data: AssistantData, health: Boolean, lang: String = "ar"): String {
        val q = normalize(value)
        val en = lang == "en" || (Regex("[a-z]", RegexOption.IGNORE_CASE).containsMatchIn(q) && !Regex("[\u0600-\u06ff]").containsMatchIn(q))
        fun say(ar: String, e: String) = if (en) e else ar
        if (DOSE.containsMatchIn(q)) {
            return say(
                if (health) "اسأل الطبيب أو الصيدلي عن الجرعة والعلاج. قسم «بيتك» يساعدك تسجّل تعليمات الطبيب وتتابعها." else "اسأل الطبيب أو الصيدلي عن الجرعة والعلاج.",
                if (health) "Ask your doctor or pharmacist about doses or treatments. Family care can help you track their instructions." else "Ask your doctor or pharmacist about doses or treatments.")
        }
        if (EMERGENCY.containsMatchIn(q)) {
            return say("أهم أرقام الطوارئ في مصر:", "Emergency contacts in Egypt:") + "\n" + data.emergency.take(5).joinToString("\n") { (n, num) -> "• $n: $num" }
        }
        val serviceIds = SERVICE_IDS.firstOrNull { it.second.containsMatchIn(q) }?.first ?: emptyList()
        val service = serviceIds.firstNotNullOfOrNull { id -> data.services.firstOrNull { it.id == id } }
        if (service != null) {
            val date = service.checkedAt?.takeIf { it.isNotEmpty() } ?: say("غير مسجل", "Unavailable")
            return listOf(
                service.name,
                say("افتح قسم الخدمات الحكومية عشان تراجع الأوراق وطريقة التقديم.", "Open Government services to check the paperwork and application steps."),
                say("تاريخ قراءة الصفحة الرسمية (مش تأكيد لكل بيانات الخدمة)", "Official page read on (not a check of every field)") + " " + date +
                    (if (service.unresolvedFields.isNotEmpty()) " · " + say("غير محسوم: ", "Unresolved: ") + service.unresolvedFields.joinToString(", ") else ""),
                service.link ?: "",
            ).filter { it.isNotEmpty() }.joinToString("\n")
        }
        // What the question is about, tested BEFORE any name is looked for. A name inside a question is not evidence
        // that the question is about it: «القاهرة والجيزة» in a question about government paperwork was answered with the
        // metro-station card, because «الجيزة» is a station name, and the intent test that would have stopped it sat on
        // the line after the return that fired. So intent comes first, and a name may only answer a question that is
        // already about its own section. When in doubt this says it does not know: a wrong answer delivered confidently
        // costs more than no answer.
        val transitAsked = TRANSIT.containsMatchIn(q) || RAMSES.containsMatchIn(q) ||
            TRANSIT_PLACES.containsMatchIn(q) || TRANSIT_ROUTE.containsMatchIn(q)
        val schoolAsked = SCHOOL.containsMatchIn(q) || SCHOOL_TOPICS.containsMatchIn(q)
        if (transitAsked) {
            if (RAMSES.containsMatchIn(q)) return say("محطة «الشهداء» بتخدم ميدان رمسيس. راجع تفاصيل المسار والتعريفة في قسم المواصلات.", "Al-Shohadaa metro serves Ramses Square. Check the route and fare in Transit.")
            val station = data.metroNames.firstOrNull { normalize(it).length > 3 && q.contains(normalize(it)) }
            if (station != null) return say("محطة «$station» في دليل المترو. افتح المواصلات عشان تحدد البداية والنهاية وتراجع المسار.", "“$station” is in the metro directory. Open Transit to select your origin and destination.")
            // The bus route name never changed this sentence, only the intent did, so the route list is not read here.
            return say("افتح قسم المواصلات وحدد منين لفين. اتأكد من الميعاد والسعر عند شركة النقل قبل ما تحجز.", "Open Transit and choose your origin and destination. Confirm fares and schedules with the operator before booking.")
        }
        if (schoolAsked) return say("افتح قسم المدارس وابحث باسم المدرسة والمنطقة. راجع المصروفات مع إدارة المدرسة.", "Open Schools and search by name and area. Confirm fees directly with the school.")
        return say(NO_SAVED, NO_SAVED_EN)
    }
}
