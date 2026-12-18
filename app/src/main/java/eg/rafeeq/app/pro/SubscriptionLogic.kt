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

    /** fmtDate: en-GB dd/MM/yyyy in Cairo time, "—" when empty, "Invalid Date" when unparsable (JS toLocaleDateString does not throw). */
    fun fmtDate(iso: String?): String {
        if (iso.isNullOrEmpty()) return "—"
        return try {
            // JS Date.parse also accepts offsets and date-only strings; the
            // server has sent both shapes and they read as "Invalid Date" here.
            val instant = try { Instant.parse(iso) }
                catch (e: Exception) {
                    try { java.time.OffsetDateTime.parse(iso).toInstant() }
                    catch (e2: Exception) { java.time.LocalDate.parse(iso).atStartOfDay(CAIRO).toInstant() }
                }
            val t = instant.atZone(CAIRO)
            // Locale pinned: the default locale can print Arabic-Indic digits.
            "%02d/%02d/%04d".format(java.util.Locale.US, t.dayOfMonth, t.monthValue, t.year)
        } catch (e: Exception) { "Invalid Date" }
    }

    fun playBoughtMessage(expiresAt: String?) =
        if (expiresAt.isNullOrBlank()) ProTravelChrome.tr("تمام، Pro بقى شغال على حسابك.")
        else ProTravelChrome.tr("تم تفعيل رفيق Pro بنجاح حتى {date}", mapOf("date" to fmtDate(expiresAt)))
    fun playRestoredMessage(expiresAt: String?) =
        if (expiresAt.isNullOrBlank()) ProTravelChrome.tr("لقينا اشتراكك، Pro شغال.")
        else ProTravelChrome.tr("تم استرجاع اشتراكك حتى {date}", mapOf("date" to fmtDate(expiresAt)))
    val PLAY_RESTORE_NONE: String get() = ProTravelChrome.tr("مش لاقيين اشتراك نربطه من الموبايل ده. لو اشتركت بحساب رفيق تاني، سجّل الدخول بيه وهيظهر اشتراكك تلقائي.")
    val PLAY_RESTORE_FAILED: String get() = ProTravelChrome.tr("تعذر استرجاع الاشتراك")
    val PLAY_BUY_FAILED: String get() = ProTravelChrome.tr("العملية اتلغت أو ما اكتملتش")
    fun redeemedMessage(r: RedeemResult) = ProTravelChrome.tr("تم تفعيل باقة {package} بنجاح حتى {date}", mapOf("package" to if (r.packageName.isNullOrEmpty()) "Pro" else ProLogic.displayPackageName(r.packageName), "date" to fmtDate(r.expiresAt)))
    val REDEEM_FAILED: String get() = ProTravelChrome.tr("تعذر تفعيل الكود")
    /**
     * The plan row's own name. Play subscription ids are full Console ids while the manual plans use short ids.
     */
    fun planLabel(id: String) = when {
        id == "yearly" || id.endsWith("_yearly") -> ProTravelChrome.tr("سنوي")
        id == "quarterly" || id.endsWith("_quarterly") -> ProTravelChrome.tr("3 شهور (مصر فقط)")
        else -> ProTravelChrome.tr("شهري")
    }
    fun canRedeem(code: String, busy: Boolean) = !(busy || code.trim().length < 4)
}
