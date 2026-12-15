package eg.rafeeq.app.pro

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
    override suspend fun buy(plan: PlayPlan): String? = throw IllegalStateException("العملية اتلغت أو ما اكتملتش")
    override suspend fun restore(): String? = null
}

interface PromoRedeemer { suspend fun redeem(code: String): RedeemResult }
object NoPromoRedeemer : PromoRedeemer { override suspend fun redeem(code: String): RedeemResult = throw IllegalStateException("تعذر تفعيل الكود") }

/** Pure logic of components/SubscriptionCard.jsx. */
object SubscriptionLogic {
    const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=eg.rafeeq.app"
    private val CAIRO = ZoneId.of("Africa/Cairo")

    /** fmtDate: en-GB dd/MM/yyyy in Cairo time, "—" when empty, "Invalid Date" when unparsable (JS toLocaleDateString does not throw). */
    fun fmtDate(iso: String?): String {
        if (iso.isNullOrEmpty()) return "—"
        return try {
            val t = Instant.parse(iso).atZone(CAIRO)
            "%02d/%02d/%04d".format(t.dayOfMonth, t.monthValue, t.year)
        } catch (e: Exception) { "Invalid Date" }
    }

    fun playBoughtMessage(expiresAt: String?) = "تم تفعيل رفيق Pro بنجاح حتى ${fmtDate(expiresAt)}"
    fun playRestoredMessage(expiresAt: String?) = "تم استرجاع اشتراكك حتى ${fmtDate(expiresAt)}"
    const val PLAY_RESTORE_NONE = "مش لاقيين اشتراك نربطه من الموبايل ده. لو اشتركت بحساب رفيق تاني، سجّل الدخول بيه وهيظهر اشتراكك تلقائي."
    const val PLAY_RESTORE_FAILED = "تعذر استرجاع الاشتراك"
    const val PLAY_BUY_FAILED = "العملية اتلغت أو ما اكتملتش"
    fun redeemedMessage(r: RedeemResult) = "تم تفعيل باقة ${if (r.packageName.isNullOrEmpty()) "Pro" else ProLogic.displayPackageName(r.packageName)} بنجاح حتى ${fmtDate(r.expiresAt)}"
    const val REDEEM_FAILED = "تعذر تفعيل الكود"
    /**
     * The plan row's own name. Play subscription ids are full Console ids while the manual plans use short ids.
     */
    fun planLabel(id: String) = when {
        id == "yearly" || id.endsWith("_yearly") -> "سنوي"
        id == "quarterly" || id.endsWith("_quarterly") -> "3 شهور (مصر فقط)"
        else -> "شهري"
    }
    fun canRedeem(code: String, busy: Boolean) = !(busy || code.trim().length < 4)
}
