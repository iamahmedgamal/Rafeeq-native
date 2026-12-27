package eg.rafeeq.app.pro

import eg.rafeeq.app.i18n.ProTravelChrome

import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

/**
 * The manual Pro flow: the one Ahmed designed for the APK build, where there is no billing client and there is not
 * meant to be. The user picks a plan, pays by InstaPay or PayPal at a link the dashboard owns, uploads the transfer
 * screenshot, and the owner activates Pro from the dashboard after seeing it.
 *
 * Everything here is pure: the money, the wording, the config parsing and the request document. Nothing grants Pro.
 */

/** One plan a person can buy by hand. `months` is only used to name the plan; the price is what is charged. */
data class ManualPlan(
    val id: String, val label: String, val amount: Double, val currency: String, val months: Int,
    /** The price in dollars for the PayPal route. Fixed by the owner (10 Dec), never computed from a rate. */
    val amountUsd: Double = 0.0,
) {
    /**
     * «34.99 ج.م» and «89.99 ج.م». A whole price keeps no decimals on purpose: «90.00» reads like a number nobody
     * chose.
     */
    /** The price for the route the person picked: EGP on InstaPay, dollars on PayPal. */
    fun priceTextFor(methodId: String?): String {
        val usd = amountUsd > 0 && (methodId?.contains("paypal", true) == true)
        if (!usd) return priceText
        val whole = amountUsd == kotlin.math.floor(amountUsd)
        val n = if (whole) String.format(Locale.US, "%.0f", amountUsd) else String.format(Locale.US, "%.2f", amountUsd)
        return "$" + n
    }

    val priceText: String
        get() {
            val whole = amount > 0 && amount == kotlin.math.floor(amount) && !amount.isInfinite()
            val n = if (whole) String.format(Locale.US, "%.0f", amount) else String.format(Locale.US, "%.2f", amount)
            return n + " " + ProTravelChrome.tr(ManualPro.CURRENCY_AR)
        }
}

/** A way to pay by hand: the label the user reads and the link the app opens. */
data class ManualPayRoute(val id: String, val label: String, val url: String)

/**
 * What the dashboard says the manual flow costs and where it is paid. [routes] empty means the owner has not put the
 * links in yet, and the screen has to say that instead of showing a button that goes nowhere.
 */
data class ManualProConfig(val plans: List<ManualPlan>, val routes: List<ManualPayRoute>, val note: String) {
    val payable: Boolean get() = plans.isNotEmpty() && routes.isNotEmpty()
    fun plan(id: String): ManualPlan? = plans.firstOrNull { it.id == id }
    fun route(id: String): ManualPayRoute? = routes.firstOrNull { it.id == id }
}

/**
 * One request to activate Pro, as it is written into the support ticket the dashboard already reads.
 *
 * The screenshot travels as a data URL inside the document because the tree has no object storage and the owner's
 * rule is no paid Firebase services. [screenshotSha256] is the reference a human can compare against what they see:
 * a short digest of exactly the bytes that were uploaded, so a swapped or re-encoded image is visible as a mismatch.
 */
data class ManualPaymentRequest(
    val planId: String, val planLabel: String, val amount: Double, val currency: String,
    val methodId: String, val methodLabel: String, val paidAtMs: Long,
    val screenshotDataUrl: String, val screenshotSha256: String, val screenshotBytes: Int,
    val uid: String, val email: String, val name: String, val submittedAtMs: Long,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("planId", planId); put("planLabel", planLabel)
        put("amount", amount); put("currency", currency)
        put("methodId", methodId); put("methodLabel", methodLabel)
        put("paidAtMs", paidAtMs)
        put("screenshot", screenshotDataUrl)
        put("screenshotSha256", screenshotSha256)
        put("screenshotBytes", screenshotBytes)
        put("uid", uid); put("email", email); put("name", name)
        put("submittedAtMs", submittedAtMs)
    }

    /** The ticket body: one readable line, so the list in the dashboard says what the request is without opening it. */
    fun ticketText(): String = ManualPaymentRules.summary(this)

    companion object {
        fun fromJson(o: JSONObject?): ManualPaymentRequest? {
            if (o == null) return null
            val planId = o.optString("planId")
            if (planId.isBlank()) return null
            return ManualPaymentRequest(
                planId = planId,
                planLabel = o.optString("planLabel"),
                amount = o.optDouble("amount", 0.0),
                currency = o.optString("currency"),
                methodId = o.optString("methodId"),
                methodLabel = o.optString("methodLabel"),
                paidAtMs = o.optLong("paidAtMs"),
                screenshotDataUrl = o.optString("screenshot"),
                screenshotSha256 = o.optString("screenshotSha256"),
                screenshotBytes = o.optInt("screenshotBytes"),
                uid = o.optString("uid"),
                email = o.optString("email"),
                name = o.optString("name"),
                submittedAtMs = o.optLong("submittedAtMs"),
            )
        }
    }
}

object ManualPro {
    const val CURRENCY_CODE = "EGP"
    const val CURRENCY_AR = "ج.م"

    /** The ticket kind a payment request is written under. Deliberately not in the support form's own list. */
    const val KIND = "تفعيل برو"

    /** The line he asked for, word for word. */
    const val PENDING = "طلبك وصل، بنتأكد منه"

    const val NEED_PLAN = "اختار الباقة الأول"
    const val NEED_METHOD = "اختار حوّلت على إيه"
    const val NEED_SCREENSHOT = "ارفع صورة التحويل الأول"
    /**
     * The picked image does not fit the request document at any compression. Refused, never truncated: half a data URL
     * is a corrupt image that arrives looking like proof and cannot be opened, which is worse than a refusal.
     */
    const val TOO_BIG = "الصورة كبيرة على الطلب. جرّب سكرين شوت أصغر أو صورة بجودة أقل."
    /** The chosen file could not be read as an image. */
    const val PICK_FAILED = "الصورة ما اتقريتش. جرّب صورة تانية."
    const val SIGNED_OUT = "سجّل دخولك بحساب Google الأول عشان نربط الطلب بحسابك."
    const val SEND_FAILED = "الطلب ما اتبعتش. جرّب تاني."
    const val ROUTES_MISSING = "الدفع مش متاح دلوقتي، جرّب بعد شوية."
    const val TITLE = "الاشتراك اليدوي في رفيق Pro"
    // The upload instruction lives once, at step 3 in ManualProBlock;
    // HOW and DEFAULT_NOTE used to repeat it, so the screen said
    // «ارفع صورة التحويل» three times before the picker itself.
    const val HOW = "اختار الباقة وحوّل المبلغ على إنستاباي أو باي بال."
    const val DEFAULT_NOTE = "حوّل المبلغ بالظبط زي ما هو مكتوب."

    /** Fallback for the manual-payment flow only, not a Google Play price. */
    val DEFAULT_PLANS: List<ManualPlan> = listOf(
        ManualPlan("monthly", "شهري", 34.99, CURRENCY_CODE, 1, amountUsd = 2.0),
        ManualPlan("quarterly", "تلات شهور", 89.99, CURRENCY_CODE, 3, amountUsd = 5.0),
        ManualPlan("yearly", "سنوي", 299.99, CURRENCY_CODE, 12, amountUsd = 10.0),
    )

    /**
     * The «أوفر ٪» number for one plan, computed in the currency the person is looking at: dollars on PayPal,
     * pounds on InstaPay. Mixing the two compared $10 against a pound monthly plan and printed a number that was
     * true of neither (main, 21 Dec). Whole percent, truncated.
     */
    fun savingPercent(plans: List<ManualPlan>, plan: ManualPlan, paypal: Boolean): Int {
        fun amountIn(p: ManualPlan) = if (paypal && p.amountUsd > 0) p.amountUsd else p.amount
        val monthly = plans.firstOrNull { it.months == 1 && it.currency == plan.currency } ?: return 0
        if (plan.months <= 1 || amountIn(monthly) <= 0) return 0
        return ((amountIn(monthly) * plan.months - amountIn(plan)) / (amountIn(monthly) * plan.months) * 100).toInt()
    }

    /**
     * The amounts come from settings/pricing - the document a receipt is checked against, written only by the owner
     * through the API - and not from settings/pro, which used to carry its own copy of the numbers. Two copies of a
     * price is how the dashboard showed one price while the app still said 129. Anything missing or impossible in pricing
     * leaves the plan as it was, so a half-written document cannot zero a price.
     */
    fun withPricingAmounts(cfg: ManualProConfig, pricing: JSONObject?): ManualProConfig {
        if (pricing == null) return cfg
        val plans = cfg.plans.map { plan ->
            if (plan.id !in KNOWN_PLANS) return@map plan
            fun price(suffix: String, fallback: Double): Double {
                val amount = (pricing.opt(plan.id + suffix) as? Number)?.toDouble() ?: return fallback
                return amount.takeIf { it.isFinite() && it > 0.0 && it <= 100000.0 &&
                    java.math.BigDecimal.valueOf(it).stripTrailingZeros().scale() <= 2 } ?: fallback
            }
            plan.copy(amount = price("Egp", plan.amount), amountUsd = price("Usd", plan.amountUsd))
        }
        return cfg.copy(plans = plans)
    }

    private val KNOWN_ROUTES = listOf("instapay", "paypal")
    private val KNOWN_PLANS = setOf("monthly", "quarterly", "yearly")

    /**
     * Ahmed's own published payment links (the support buttons on the website).
     * They are the fallback when settings/pro has not arrived or carries no
     * routes yet, so the screen never says «الدفع مش متاح» while the owner
     * is in fact reachable; a route the dashboard publishes replaces its
     * fallback by id, and the dashboard can still change either link
     * without a build.
     */
    val DEFAULT_ROUTES: List<ManualPayRoute> = listOf(
        ManualPayRoute("instapay", "إنستاباي", "https://ipn.eg/S/iamahmedgamal/instapay/7vhhFI"),
        ManualPayRoute("paypal", "باي بال", "https://paypal.me/iamahmedgamal"),
    )

    fun defaults(): ManualProConfig = ManualProConfig(DEFAULT_PLANS, DEFAULT_ROUTES, DEFAULT_NOTE)

    /**
     * The `settings/pro` document, written from the dashboard. Every field that is missing, unknown or impossible
     * falls back to the code default, and a link that is not https is dropped rather than opened: a config document
     * must not be able to send the app anywhere it likes.
     */
    fun configFrom(raw: JSONObject?): ManualProConfig {
        val base = defaults()
        if (raw == null) return base

        val plans = mutableListOf<ManualPlan>()
        val arr = raw.optJSONArray("plans")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                if (id !in KNOWN_PLANS || plans.any { it.id == id }) continue
                val label = o.optString("label").trim().take(24)
                val months = o.optInt("months", 0).takeIf { it in 1..24 } ?: 1
                val fallback = base.plans.firstOrNull { it.id == id }
                // Amounts are settings/pricing's alone (withPricingAmounts overlays them); a copy in
                // settings/pro is how the app kept asking 129 after the owner set the price, so it is ignored.
                // copy(), not a fresh ManualPlan: the rebuild dropped amountUsd to 0.0, so the dollar prices showed
                // correctly until the dashboard settings loaded and then snapped back to pounds (main, 21 Dec).
                plans += fallback?.copy(id = id, label = label.ifEmpty { fallback.label }, months = months)
                    ?: ManualPlan(id, label.ifEmpty { id }, 0.0, CURRENCY_CODE, months)
            }
        }
        val finalPlans = if (plans.isEmpty()) base.plans else plans.sortedBy { p -> base.plans.indexOfFirst { it.id == p.id } }

        val routes = mutableListOf<ManualPayRoute>()
        val routesArr = raw.optJSONArray("routes")
        if (routesArr != null) {
            for (i in 0 until routesArr.length()) {
                val o = routesArr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim().lowercase()
                if (id !in KNOWN_ROUTES || routes.any { it.id == id }) continue
                val url = o.optString("url").trim()
                if (!url.startsWith("https://") || url.length > 300) continue
                val label = o.optString("label").trim().take(24).ifEmpty { defaultRouteLabel(id) }
                routes += ManualPayRoute(id, label, url)
            }
        }

        val note = raw.optString("note").trim().take(180).ifEmpty { DEFAULT_NOTE }
        // Published routes win by id; a route the dashboard has not
        // published yet keeps its published fallback instead of vanishing
        // (an empty settings/pro used to leave the screen unpayable).
        val finalRoutes = KNOWN_ROUTES.map { id -> routes.firstOrNull { it.id == id } ?: DEFAULT_ROUTES.first { it.id == id } }
        return ManualProConfig(finalPlans, finalRoutes, note)
    }

    fun defaultRouteLabel(id: String): String = when (id) {
        "instapay" -> "إنستاباي"
        "paypal" -> "باي بال"
        else -> id
    }
}

object ManualPaymentRules {

    /**
     * A Firestore document is capped at 1 MiB. The screenshot rides inside the ticket, so it has to leave room for the
     * rest of the document: 700k characters of data URL is about 525 KB of image, well inside the cap with space left
     * for the text, the device block and the thread.
     */
    const val MAX_DATA_URL_CHARS = 700_000

    /** Longest edge kept when a screenshot is resized. A phone screenshot is wider than this and readable when halved. */
    const val MAX_EDGE_PX = 1280
    const val JPEG_QUALITY = 72

    /** Short, stable reference to the exact bytes uploaded: 16 hex characters, enough to spot a swapped image. */
    fun digest(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(16)
        for (i in 0 until 8) {
            val v = md[i].toInt() and 0xFF
            sb.append("0123456789abcdef"[v shr 4])
            sb.append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }

    /** The digest of an already-encoded data URL, for a reader that only has the string. */
    fun digestOf(dataUrl: String): String {
        val comma = dataUrl.indexOf(',')
        if (comma < 0) return ""
        return try {
            digest(java.util.Base64.getDecoder().decode(dataUrl.substring(comma + 1)))
        } catch (e: Exception) { "" }
    }

    /** The first thing that stops the form, or null when it may be sent. */
    fun validate(plan: ManualPlan?, route: ManualPayRoute?, screenshot: String): String? = when {
        plan == null -> ProTravelChrome.tr(ManualPro.NEED_PLAN)
        route == null -> ProTravelChrome.tr(ManualPro.NEED_METHOD)
        // A plan with no real amount or a route that is not https is a broken
        // config, not something to collect a payment screenshot against.
        !plan.amount.isFinite() || plan.amount <= 0 -> ProTravelChrome.tr(ManualPro.ROUTES_MISSING)
        // A PayPal route needs a dollar amount (reviewer, 24 Dec): the request would be recorded in pounds and the
        // server refuses it at review time (server/_paymentReview.js:37 wants USD for anything but InstaPay), so the
        // person waits on a request that can never be approved. `!(amountUsd > 0)` on purpose: it refuses NaN too,
        // which `<= 0` would let through.
        route.id.contains("paypal", true) && !(plan.amountUsd > 0) -> ProTravelChrome.tr(ManualPro.ROUTES_MISSING)
        !route.url.startsWith("https://") -> ProTravelChrome.tr(ManualPro.ROUTES_MISSING)
        screenshot.isBlank() -> ProTravelChrome.tr(ManualPro.NEED_SCREENSHOT)
        // Anything that is not an image data URL arrives as unopenable "proof".
        !screenshot.startsWith("data:image/") || !screenshot.contains(";base64,") ->
            ProTravelChrome.tr(ManualPro.PICK_FAILED)
        screenshot.length > MAX_DATA_URL_CHARS -> ProTravelChrome.tr(ManualPro.TOO_BIG)
        else -> null
    }

    /** One line a human reads in the ticket list. No dash and no zero where a value does not exist. */
    fun summary(r: ManualPaymentRequest): String {
        val safeAmount = if (r.amount.isFinite()) r.amount else 0.0
        val amount = String.format(Locale.US, if (safeAmount == kotlin.math.floor(safeAmount)) "%.0f" else "%.2f", safeAmount)
        val parts = mutableListOf(ProTravelChrome.tr("طلب تفعيل Pro"), ProTravelChrome.tr(r.planLabel))
        parts += if (r.currency == "USD") "$" + amount else "$amount ${ProTravelChrome.tr(ManualPro.CURRENCY_AR)}"
        if (r.methodLabel.isNotBlank()) parts += ProTravelChrome.tr(r.methodLabel)
        val paidDate = ProDateFormat.dmy(r.paidAtMs)
        if (paidDate.isNotEmpty()) parts += ProTravelChrome.tr("تاريخ التحويل: {date}", mapOf("date" to paidDate))
        parts += ProTravelChrome.tr(
            "صورة التحويل {v} ({kb} ك.ب)",
            mapOf("v" to r.screenshotSha256, "kb" to (r.screenshotBytes / 1024)),
        )
        return parts.joinToString(" · ")
    }

    fun bytesLabel(bytes: Int): String = when {
        bytes <= 0 -> ""
        bytes < 1024 -> ProTravelChrome.tr("{bytes} بايت", mapOf("bytes" to bytes))
        else -> (bytes / 1024).toString() + ProTravelChrome.tr(" ك.ب")
    }
}

/** «5 ديسمبر 2026» in Cairo time: the app's one date shape (main, 19 Dec), Latin numerals. */
object ProDateFormat {
    private val CAIRO = java.time.ZoneId.of("Africa/Cairo")
    fun dmy(ms: Long): String {
        if (ms <= 0L) return ""
        val d = runCatching { java.time.Instant.ofEpochMilli(ms).atZone(CAIRO) }.getOrNull() ?: return ""
        return eg.rafeeq.app.i18n.GregorianMonths.dateAr(d.dayOfMonth, d.monthValue, d.year) ?: ""
    }
}
