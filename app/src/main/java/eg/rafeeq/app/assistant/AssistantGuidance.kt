package eg.rafeeq.app.assistant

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

    private val DOSE = Regex("جرعه|جرعات|وصفه طبي|dose|dosage|prescription|diagnos", RegexOption.IGNORE_CASE)
    private val EMERGENCY = Regex("طوارئ|اسعاف|نجده|مطافي|حريق|emergency|ambulance")
    private val SERVICE_IDS = listOf(
        "id" to Regex("بطاقتي|بطاقه|رقم قومي|سجل مدني|national id"),
        "passport" to Regex("باسبور|جواز سفر|جوازات|passport"),
        "criminal-record" to Regex("فيش|صحيفه الحاله|تشبيه|criminal record"),
        "notary" to Regex("توكيل|شهر عقاري|notary"),
    )
    private val RAMSES = Regex("رمسيس|محطه مصر|الشهداء|ramses")
    private val TRANSIT = Regex("سوبر جيت|جو باص|بلو باص|سفر|train|bus|metro|transit|مواصلات|قطار|مترو")
    private val SCHOOL = Regex("مدرسه|مدارس|مصروفات|school")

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
        val serviceId = SERVICE_IDS.firstOrNull { it.second.containsMatchIn(q) }?.first
        val service = data.services.firstOrNull { it.id == serviceId }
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
        if (RAMSES.containsMatchIn(q)) return say("محطة «الشهداء» بتخدم ميدان رمسيس. راجع تفاصيل المسار والتعريفة في قسم المواصلات.", "Al-Shohadaa metro serves Ramses Square. Check the route and fare in Transit.")
        val station = data.metroNames.firstOrNull { normalize(it).length > 3 && q.contains(normalize(it)) }
        if (station != null) return say("محطة «$station» في دليل المترو. افتح المواصلات عشان تحدد البداية والنهاية وتراجع المسار.", "“$station” is in the metro directory. Open Transit to select your origin and destination.")
        val route = data.busRoutes.firstOrNull { it.isNotEmpty() && q.contains(normalize(it)) }
        if (route != null || TRANSIT.containsMatchIn(q)) return say("افتح قسم المواصلات وحدد منين لفين. اتأكد من الميعاد والسعر عند شركة النقل قبل ما تحجز.", "Open Transit and choose your origin and destination. Confirm fares and schedules with the operator before booking.")
        val school = data.schoolNames.firstOrNull { normalize(it).length > 5 && q.contains(normalize(it)) }
        if (school != null || SCHOOL.containsMatchIn(q)) return say("افتح قسم المدارس وابحث باسم المدرسة والمنطقة. راجع المصروفات مع إدارة المدرسة.", "Open Schools and search by name and area. Confirm fees directly with the school.")
        return say("اكتب اسم الخدمة أو نقطة البداية والنهاية. تقدر كمان تستخدم بحث الرئيسية عشان تفتح القسم بنفسك.", "Enter the service name or your origin and destination. You can also open a section from the home search.")
    }
}
