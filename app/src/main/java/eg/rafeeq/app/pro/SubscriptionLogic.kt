package eg.rafeeq.app.pro

import eg.rafeeq.app.i18n.ProTravelChrome

import java.time.Instant
import java.time.ZoneId

/** Play plan row after the store lookup (playBilling.js loadPlayPlans): product id is "monthly", "quarterly" or "yearly". */
data class PlayPlan(val id: String, val productId: String, val priceString: String)

data class RedeemResult(val packageName: String?, val expiresAt: String?)

/** Seams for the live Play Billing library and the promo API. Real implementations come later; the defaults answer "nothing". */
interface PlayBilling {
    /**
     * False until a real billing implementation exists. The card uses this to say the subscription is not open yet
     * instead of showing a buy row that can only fail, or a store link that cannot complete a purchase.
     */
    val available: Boolean get() = false
    suspend fun loadPlans(): List<PlayPlan>
    /** Returns the new expiry ISO string, or throws with the user-facing message. */
    suspend fun buy(plan: PlayPlan): String?
    /** null when no purchase is found to restore. */
    suspend fun restore(): String?
}

object NoPlayBilling : PlayBilling {
    override suspend fun loadPlans(): List<PlayPlan> = emptyList()
    override suspend fun buy(plan: PlayPlan): String? = throw IllegalStateException(ProTravelChrome.tr("العملية اتلغت أو ما اكتملتش"))
    override suspend fun restore(): String? = null
}

interface PromoRedeemer { suspend fun redeem(code: String): RedeemResult }
object NoPromoRedeemer : PromoRedeemer { override suspend fun redeem(code: String): RedeemResult = throw IllegalStateException(ProTravelChrome.tr("تعذر تفعيل الكود")) }

/** Pure logic of components/SubscriptionCard.jsx. */
object SubscriptionLogic {
    const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=eg.rafeeq.app"
    private val CAIRO = ZoneId.of("Africa/Cairo")

    /**
     * fmtDate: the day in words in Cairo time («5 ديسمبر 2026»), «—» when empty or unparsable (the JS
     * toLocaleDateString this mirrors does not throw; an English "Invalid Date" inside an Arabic app was
     * worse than a dash - main, 19 Dec). This used to mirror the website's en-GB
     * dd/MM/yyyy; main's written decision (19 Dec) unified the app on the Arabic month shape it already
     * owns, Latin numerals only, and left the website on its own format.
     */
    fun fmtDate(iso: String?): String {
        if (iso.isNullOrEmpty()) return "—"
        return try {
            // JS Date.parse also accepts offsets and date-only strings; the
            // server has sent both shapes and neither parses here; the caller gets «—».
            val instant = try { Instant.parse(iso) }
                catch (e: Exception) {
                    try { java.time.OffsetDateTime.parse(iso).toInstant() }
                    catch (e2: Exception) { java.time.LocalDate.parse(iso).atStartOfDay(CAIRO).toInstant() }
                }
            val t = instant.atZone(CAIRO)
            // Latin numerals by construction: GregorianMonths.dateAr interpolates the ints and translates
            // only the month name, so no locale can turn the digits Arabic-Indic.
            eg.rafeeq.app.i18n.GregorianMonths.dateAr(t.dayOfMonth, t.monthValue, t.year) ?: "—"
        } catch (e: Exception) { "—" }
    }

    fun playBoughtMessage(expiresAt: String?) =
        if (expiresAt.isNullOrBlank()) ProTravelChrome.tr("تمام، Pro بقى شغال على حسابك.")
        else ProTravelChrome.tr("رفيق Pro اتفعّل لحد {date}.", mapOf("date" to fmtDate(expiresAt)))
    fun playRestoredMessage(expiresAt: String?) =
        if (expiresAt.isNullOrBlank()) ProTravelChrome.tr("لقينا اشتراكك، Pro شغال.")
        else ProTravelChrome.tr("تم استرجاع اشتراكك حتى {date}", mapOf("date" to fmtDate(expiresAt)))
    val PLAY_RESTORE_NONE: String get() = ProTravelChrome.tr("مش لاقيين اشتراك نربطه من الموبايل ده. لو اشتركت بحساب رفيق تاني، سجّل الدخول بيه وهيظهر اشتراكك تلقائي.")
    val PLAY_RESTORE_FAILED: String get() = ProTravelChrome.tr("تعذر استرجاع الاشتراك")
    val PLAY_BUY_FAILED: String get() = ProTravelChrome.tr("العملية اتلغت أو ما اكتملتش")
    fun redeemedMessage(r: RedeemResult) = ProTravelChrome.tr("باقة {package} اتفعّلت لحد {date}.", mapOf("package" to if (r.packageName.isNullOrEmpty()) "Pro" else ProLogic.displayPackageName(r.packageName), "date" to fmtDate(r.expiresAt)))
    val REDEEM_FAILED: String get() = ProTravelChrome.tr("تعذر تفعيل الكود")
    /**
     * The plan row's own name. Play subscription ids are full Console ids while the manual plans use short ids.
     */
    fun planLabel(id: String) = when {
        id == "yearly" || id.endsWith("_yearly") -> ProTravelChrome.tr("سنوي")
        id == "quarterly" || id.endsWith("_quarterly") -> ProTravelChrome.tr("3 شهور (مصر فقط)")
        else -> ProTravelChrome.tr("شهري")
    }
    // The same cleaning the redeem itself sends (reviewer, 24 Dec): `trim().length` counted punctuation, so a
    // code of dashes lit the button and then failed at the server. Whatever `canRedeem` allows must be a code the
    // server would actually look up.
    fun canRedeem(code: String, busy: Boolean) = !(busy || PromoRedeemLogic.cleanCode(code).length < 4)
}
