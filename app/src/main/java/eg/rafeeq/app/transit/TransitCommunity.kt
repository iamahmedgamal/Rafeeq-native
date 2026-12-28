package eg.rafeeq.app.transit

/**
 * Port of the constants and rules inside legacy components/CommunityTransit.jsx that are not already in
 * [Moderation] (which owns ROUTE_STATUSES, REPORT_REASONS, computeNextRouteStatus, canSubmitTransitAction and
 * fareReviewed). Pure data and rules: no Compose, no Android, so kotlinc can compile and test it alone.
 *
 * Every Arabic string here is copied from the legacy source with its legacy branch, so a string diff against
 * CommunityTransit.jsx is zero for the surface this file feeds.
 */
object TransitCommunity {
    data class Mode(val id: String, val labelAr: String, val labelEn: String, val prefix: String)

    /** Legacy TRANSPORT_MODES, same order, same prefixes. */
    val MODES: List<Mode> = listOf(
        Mode("microbus", "ميكروباص", "Microbus", "ميكروباص"),
        Mode("bus", "نقل عام / ميني باص", "Public Bus / Minibus", "أتوبيس"),
        Mode("intercity", "سوبر جيت / سفر", "Intercity Coach", "باص سفر"),
        Mode("train", "قطارات", "Rail", "قطار"),
        Mode("metro", "مترو الأنفاق", "Metro", "مترو"),
        Mode("brt", "الترددي BRT", "BRT", "BRT"),
        Mode("lrt", "قطار العاصمة LRT", "LRT", "LRT"),
        Mode("monorail", "المونوريل", "Monorail", "مونوريل")
    )

    /**
     * Ahmed's rule (2026-12-11): a suggested line is a logical road type only —
     * microbus, public bus/minibus, or SuperJet/intercity. Metro, train, BRT,
     * LRT and monorail are fixed networks with official data; nobody suggests
     * them. [MODES] keeps every legacy mode so stored suggestions of those
     * types still display with their honest label; only the picker and the
     * filter are restricted to [SUGGESTABLE_MODES].
     */
    val SUGGESTABLE_MODES: List<Mode> = MODES.filter { it.id in setOf("microbus", "bus", "intercity") }

    fun isSuggestable(modeId: String?): Boolean = SUGGESTABLE_MODES.any { it.id == modeId }

    /** The mode a new suggestion may carry; anything else falls back to microbus, never a fixed network. */
    fun suggestableMode(modeId: String?): Mode =
        SUGGESTABLE_MODES.firstOrNull { it.id == modeId } ?: SUGGESTABLE_MODES[0]

    /** Honest Arabic label for any stored mode, including legacy fixed-network suggestions. */
    fun modeLabelAr(modeId: String?): String =
        MODES.firstOrNull { it.id == modeId }?.labelAr ?: "مواصلة"

    /**
     * Server award on approval (legacy api/transit.js transitApprove, default
     * 10, plus a transit_reward notification). Surfaced in the UI exactly as
     * audited; no other amount is promised anywhere.
     */
    const val POINTS_ON_APPROVAL = 10
    const val POINTS_NOTE = "لو خطك اتعتمد من الإدارة هتكسب 10 نقاط مكافآت، وهيوصلك إشعار بالاعتماد."
    const val SUGGESTER_PREFIX = "اقترحه: "

    /**
     * The suggester's display name when the stored route carries one. The
     * repository adds createdBy (a uid) at the boundary; a uid is never shown
     * as a name, so only explicit name fields count. Empty when absent —
     * the card then shows nothing rather than inventing an author.
     */
    fun suggesterName(route: JMap): String {
        for (key in listOf("createdByName", "authorName", "displayName", "suggestedByName", "suggestedBy")) {
            val v = T.trim(T.strOr(route[key]))
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    val INTERCITY_COMPANIES: List<String> = listOf(
        "سوبر جيت (الاتحاد العربي للنقل البري)",
        "الاتحاد العربي للنقل البري (مشغّل سوبر جيت)",
        "الحصان الذهبي (Golden Horse)",
        "جو باص (Go Bus)",
        "بلو باص (Blue Bus)",
        "سويفل (Swvl)",
        "وايت باص (White Bus)",
        "شرق الدلتا للنقل والسياحة",
        "غرب ووسط الدلتا للنقل والسياحة",
        "الصعيد للنقل والسياحة (EGBus)",
        "أخرى"
    )

    val BUS_OPERATORS: List<String> = listOf(
        "هيئة النقل العام بالقاهرة",
        "مواصلات مصر (Mwasalat Misr)",
        "ميني باص / جمعية نقل جماعي",
        "نقل داخلي بالمحافظات",
        "أتوبيس العاصمة الإدارية"
    )

    /** Legacy EGYPT_CITIES, same order. */
    val CITIES: List<String> = listOf(
        "القاهرة (رمسيس / الترجمان / ألماظة)",
        "الجيزة (المنيب / مشعل / الحصري)",
        "الإسكندرية (محرم بك / سيدي جابر)",
        "6 أكتوبر والشيخ زايد",
        "القاهرة الجديدة (التجمع الخامس)",
        "العاصمة الإدارية الجديدة",
        "العاشر من رمضان",
        "بنها (القليوبية)",
        "طنطا (الغربية)",
        "المنصورة (الدقهلية)",
        "الزقازيق (الشرقية)",
        "شبين الكوم (المنوفية)",
        "دمنهور (البحيرة)",
        "كفر الشيخ",
        "دمياط ورأس البر",
        "بورسعيد",
        "الإسماعيلية",
        "السويس والعين السخنة",
        "الغردقة والجونة",
        "شرم الشيخ ودهب",
        "مرسى مطروح والساحل الشمالي",
        "الفيوم",
        "بني سويف",
        "المنيا",
        "أسيوط",
        "سوهاج",
        "قنا",
        "الأقصر",
        "أسوان",
        "العريش (شمال سيناء)",
        "الخارجة والداخلة (الوادي الجديد)"
    )

    /** Legacy cooldowns: submitRoute 30000, confirmRoute 5000, sendReport 10000. */
    const val SUBMIT_COOLDOWN_MS = 30_000L
    const val CONFIRM_COOLDOWN_MS = 5_000L
    const val REPORT_COOLDOWN_MS = 10_000L

    /** Legacy route card and form strings, kept here so the composable holds no literals of its own. */
    const val TITLE = "اقترح خط مواصلات"
    const val SUBTITLE = "اختار نوع المواصلة، وحدد البداية والوصول والأجرة."
    const val ADD = "أضف خط مواصلات"
    const val CANCEL = "إلغاء"
    const val STEP1 = "1. اختر نوع المواصلة:"
    const val STEP3 = "3. من فين لفين؟ (اختر من القائمة المنسدلة أو اكتب اسم المنطقة/المدينة):"
    const val STEP4 = "4. الأجرة والمواعيد (اكتب السعر لو متأكد منه فقط):"
    const val SERVICE_CLASS_LABEL = "فئة الخدمة (اختياري):"
    const val SERVICE_CLASS_NONE = "غير محددة"
    const val OPTIONAL = "— اختياري —"
    const val QUICK_PICK = "اختيار سريع:"
    const val FROM_HINT = "من: نقطة البداية (اختر أو اكتب)..."
    const val TO_HINT = "إلى: نقطة النهاية / الوصول (اختر أو اكتب)..."
    const val LINE_BUS_LABEL = "رقم الأتوبيس / الخط (مثال: M5 أو 111):"
    const val LINE_TRAIN_LABEL = "رقم القطار إن وجد (مثال: 980):"
    const val LINE_OTHER_LABEL = "اسم إضافي للخط أو الشركة (اختياري):"
    const val LINE_BUS_HINT = "مثال: M5 أو 356"
    const val LINE_AUTO_HINT = "يُملأ تلقائياً من اختياراتك لو تركته فارغاً"
    const val FARE_HINT = "الأجرة لو متأكد (اختياري، بتتراجع قبل ما تظهر)"
    const val SCHEDULE_HINT = "مواعيد العمل أو القيام (اختياري)"
    const val STOPS_HINT = "المحطات أو المناطق الوسيطة في الطريق (اختياري — افصل بفاصلة ،)"
    const val NOTES_HINT = "ملاحظة تساعد الركاب (مثال: بيقف قدام مخرج مترو كذا أو بياخد الدائري)..."
    const val SUBMIT = "نشر خط المواصلات لمساعدة الناس ✓"
    const val FILTER_ALL = "كل الخطوط المضافة"
    const val STOPS_PREFIX = "المحطات: "
    const val CONFIRM_ACTION = "تأكيد المعلومة"
    const val REPORT_ACTION = "إبلاغ عن تغيير"
    const val REPORT_SEND = "إرسال البلاغ"
    const val REPORT_NOTE_HINT = "تفاصيل أو مصدر (اختياري)"
    const val REPORT_PROPOSED_FARE = "الأجرة الصحيحة في رأيي"
    const val REPORT_PROPOSED_STOPS = "المحطات أو المسار الصحيح"
    const val REPORT_PROPOSED_ARIA = "الصحيح في رأيك"
    const val REPORT_DISCLAIMER = "اقتراحك بيروح للمراجعة. المعروض دلوقتي مش بيتغير لحد ما يتراجع."
    const val EMPTY_TITLE = "لا توجد خطوط مجتمعية مضافة بعد"
    const val EMPTY_HINT = "كن أول من يضيف خط مواصلات ليساعد غيره."
    const val EMPTY_ACTION = "ضيف خط"
    const val FARE_NOT_REVIEWED = "الأجرة: مش معروضة لحد ما تتراجع وتتوثق من مصدر"
    /**
     * One template, not three fragments glued together (28 Dec, coverage tool): the composed sentence used to be
     * the lookup key, so it could never match a dictionary entry and the line stayed Arabic on an English screen.
     */
    const val FARE_REVIEWED = "الأجرة: {fare} · اتراجعت {date} ({evidence})"
    const val SCHEDULE_PREFIX = "المواعيد: "
    const val CONFIRMS_PREFIX = "تأكيدات: "
    const val REPORTS_PREFIX = "إبلاغات: "

    const val MSG_MISSING_OD = "اختر أو اكتب نقطة البداية ونقطة الوصول"
    const val MSG_WAIT_SUBMIT = "انتظر 30 ثانية قبل إرسال خط جديد"
    const val MSG_NEED_SIGNIN = "سجّل الدخول بحساب جوجل الأول عشان تضيف خط جديد."
    const val MSG_SUBMITTED = "وصل اقتراحك، وهيراجعه فريق رفيق والمجتمع قبل ما يظهر على الخريطة."
    const val MSG_SAVE_FAILED = "تعذر حفظ الخط، تأكد من الاتصال بالإنترنت."
    const val MSG_CONFIRMED = "تم تسجيل تأكيدك للخط."
    const val MSG_CONFIRM_FAILED = "تعذر الاتصال بالسيرفر، جرّب تاني."
    const val MSG_CONFIRM_OFFLINE = "تعذر الاتصال بالخادم لتسجيل التأكيد."
    const val MSG_WAIT_REPORT = "انتظر قليلاً قبل إرسال بلاغ آخر"
    const val MSG_REPORT_SENT = "تم إرسال البلاغ للمراجعة دون حذف البيانات السابقة."
    const val MSG_REPORT_FAILED = "تعذر إرسال البلاغ."
    const val MSG_REPORT_OFFLINE = "تعذر الاتصال بالخادم لإرسال البلاغ."

    fun mode(id: String?): Mode = MODES.firstOrNull { it.id == id } ?: MODES[0]

    /** Legacy label above the provider select. */
    fun providerLabel(modeId: String?): String = when (modeId) {
        "intercity" -> "2. اختر شركة الباص:"
        "bus" -> "2. اختر جهة الأتوبيس / الميني باص:"
        "train" -> "2. اختر درجة القطار:"
        else -> "2. اختر الشبكة:"
    }

    /** Legacy label above the line-number field. */
    fun lineLabel(modeId: String?): String = when (modeId) {
        "bus" -> LINE_BUS_LABEL
        "train" -> LINE_TRAIN_LABEL
        else -> LINE_OTHER_LABEL
    }

    /**
     * Legacy providerOptions: the mode's operator list, or the train class labels for rail, or the single fixed
     * network name for metro/BRT/LRT, or the two monorail networks. Microbus hubs are places, not operators.
     */
    fun providerOptions(modeId: String?, trainClassLabels: List<String>): List<String> = when (modeId) {
        "intercity" -> INTERCITY_COMPANIES
        "bus" -> BUS_OPERATORS
        "train" -> trainClassLabels.filter { it.isNotBlank() }
        "metro" -> listOf("مترو الأنفاق")
        "brt" -> listOf("الأتوبيس الترددي BRT")
        "lrt" -> listOf("قطار العاصمة LRT")
        "monorail" -> listOf("مونوريل شرق النيل", "مونوريل غرب النيل")
        else -> emptyList()
    }

    /** Legacy service class options per mode (the inline ternary in the form). */
    fun serviceClasses(modeId: String?): List<String> = when (modeId) {
        "intercity" -> listOf("اقتصادي", "مكيف", "سياحي", "VIP", "رجال أعمال", "مميز")
        "train" -> listOf("ثالثة تهوية", "ثالثة مكيفة", "ثانية مكيفة", "أولى مكيفة", "VIP", "نوم")
        "bus" -> listOf("عادي", "مكيف", "ميني باص", "مميز")
        else -> listOf("عادي", "مكيف", "مميز")
    }

    /**
     * Legacy autoName: a typed name wins; otherwise the mode prefix, the provider in brackets, «خط N» and
     * «origin - destination», each only when present, joined by single spaces.
     */
    fun autoName(modeId: String?, nameOverride: String, provider: String, lineNo: String, origin: String, destination: String): String {
        val typed = T.trim(nameOverride)
        if (typed.isNotEmpty()) return typed
        val m = mode(modeId)
        val parts = ArrayList<String>()
        parts.add(m.prefix)
        if (provider.isNotEmpty()) parts.add("($provider)")
        val line = T.trim(lineNo)
        if (line.isNotEmpty()) parts.add("خط $line")
        val o = T.trim(origin)
        val d = T.trim(destination)
        if (o.isNotEmpty() && d.isNotEmpty()) parts.add("$o - $d")
        return parts.joinToString(" ")
    }

    /** Legacy stops: split on the Arabic comma or the Latin one, trim, drop empties. */
    fun stops(raw: String): List<String> = raw.split(Regex("[،,]")).map { T.trim(it) }.filter { it.isNotEmpty() }

    /** The places a mode offers in the origin/destination suggestions, gathered from the bundled data. */
    data class Places(
        val hubs: List<String> = emptyList(),
        val hubRoutes: List<String> = emptyList(),
        val trainStations: List<String> = emptyList(),
        val metroStations: List<String> = emptyList(),
        val brtStations: List<String> = emptyList(),
        val lrtStations: List<String> = emptyList(),
        val monorailStations: List<String> = emptyList()
    )

    /** Legacy placeSuggestions, mode by mode, same slices (35 hub routes, 25 metro stations, 10 cities). */
    fun placeSuggestions(modeId: String?, places: Places): List<String> {
        fun distinct(vararg lists: List<String>): List<String> {
            val seen = LinkedHashSet<String>()
            for (l in lists) for (s in l) if (s.isNotBlank()) seen.add(s)
            return seen.toList()
        }
        return when (modeId) {
            "intercity" -> distinct(CITIES, places.hubs)
            "train" -> distinct(places.trainStations, CITIES)
            "metro" -> places.metroStations
            "brt" -> places.brtStations
            "lrt" -> places.lrtStations
            "monorail" -> places.monorailStations
            "bus" -> distinct(places.hubs, places.metroStations.take(25), CITIES.take(10))
            else -> distinct(places.hubs, places.hubRoutes.take(35), CITIES)
        }
    }

    /** Legacy visibleRoutes: rejected routes are hidden, and the filter also matches a name carrying the mode prefix. */
    fun visibleRoutes(routes: List<JMap>, modeFilter: String): List<JMap> {
        val known = MODES.firstOrNull { it.id == modeFilter }
        return routes.filter { T.strOr(it["status"]) != "rejected" }.filter { r ->
            if (modeFilter == "all") true
            else if (T.strOr(r["mode"]) == modeFilter) true
            else known == null || T.strOr(r["name"]).contains(known.prefix)
        }
    }

    /**
     * The fare line of a route card. Empty when the route carries no fare at all (legacy renders nothing).
     * A fare that has no separate staff review for that exact text is shown as not displayed, never as a price.
     */
    /** A line to draw, as a key plus its placeholders, so the dictionary is asked about a stable key. */
    data class FareLine(val key: String, val args: Map<String, String> = emptyMap())

    fun fareLine(route: JMap): FareLine? {
        // Ahmed's fare rule (20 Dec): a microbus fare is not published officially, so no number is shown for a
        // microbus line at all - not an official one, not a suggested one, not an approximate one. The suggestion
        // stays in the record; the screen says nothing about its price.
        if (T.strOr(route["mode"]) == "microbus") return null
        val fare = route["fare"]
        if (!T.truthy(fare)) return null
        if (!Moderation.fareReviewed(route)) return FareLine(FARE_NOT_REVIEWED)
        @Suppress("UNCHECKED_CAST") val review = route["fareReview"] as? JMap ?: return FareLine(FARE_NOT_REVIEWED)
        val verified = T.strOr(review["verifiedAt"])
        val day = if (verified.length >= 10) verified.substring(0, 10) else verified
        return FareLine(
            FARE_REVIEWED,
            mapOf(
                "fare" to T.strOr(fare),
                "date" to DateFormat.dmy(day),
                "evidence" to T.strOr(review["evidence"]),
            ),
        )
    }

    /**
     * The document a submit writes: the legacy addDoc payload field by field, except createdBy and the two
     * server timestamps, which the repository adds at the boundary.
     */
    fun draft(modeId: String?, nameOverride: String, provider: String, lineNo: String, origin: String, destination: String,
              stopsRaw: String, fare: String, schedule: String, description: String, serviceClass: String): JMap {
        // New suggestions are road types only (see SUGGESTABLE_MODES); a fixed-network
        // mode id can never be written by a new submit, whatever the caller passes.
        val m = suggestableMode(modeId)
        val o = T.trim(origin)
        val d = T.trim(destination)
        val p = T.trim(provider)
        return linkedMapOf(
            "name" to autoName(modeId, nameOverride, p, lineNo, o, d),
            "mode" to m.id,
            "provider" to if (p.isNotEmpty()) p else m.prefix,
            "serviceClass" to T.trim(serviceClass),
            "lineNo" to T.trim(lineNo),
            "description" to T.trim(description),
            "origin" to o,
            "destination" to d,
            "stops" to stops(stopsRaw),
            "fare" to T.trim(fare),
            "schedule" to T.trim(schedule),
            "status" to "unconfirmed",
            "version" to 1.0,
            "confirmCount" to 0.0,
            "reportCount" to 0.0,
            "history" to emptyList<Any?>()
        )
    }

    /** Status label and tone for the route card pill, from the shared [Moderation] table. */
    fun statusOf(route: JMap): Pair<String, String> =
        Moderation.ROUTE_STATUSES[T.strOr(route["status"])] ?: Moderation.ROUTE_STATUSES.getValue("unconfirmed")
}
