package eg.rafeeq.app.pro

import eg.rafeeq.app.i18n.ProTravelChrome

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** A subscriptions/{uid} document with every time already converted to epoch ms (Firestore Timestamp.toMillis or Date.parse). null = missing or unparsable (NaN in JS). */
data class SubscriptionDoc(
    val tier: String? = null, val status: String? = null,
    val expiresAtMs: Long? = null, val graceUntilMs: Long? = null, val graceForExpiryMs: Long? = null,
    val startsAt: String? = null, val packageName: String? = null, val lastCode: String? = null,
    /** True when the document has an expiresAt field at all (the JS tests it for truthiness before parsing). */
    val hasExpiresAt: Boolean = expiresAtMs != null,
    /**
     * The document carries an expiresAt this app could not read (Ahmed, 24 Dec): not "no expiry" and not "expired" -
     * unknown. The reader answers with the last state the device knew and asks the server again.
     */
    val expiresUnreadable: Boolean = false,
)

data class SubscriptionStatus(
    val isPro: Boolean, val tier: String, val daysRemaining: Int, val isExpiringSoon: Boolean,
    val startsAt: String?, val expiresAt: String?, val packageName: String,
    val inRenewalGrace: Boolean = false, val lastCode: String = "",
)

/** Port of utils/proLogic.js computeSubscriptionStatus. */
object ProLogic {
    private val ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
    // A corrupt far-future expiry must not crash the status read.
    private fun iso(ms: Long): String? = runCatching { ISO.format(Instant.ofEpochMilli(ms)) }.getOrNull()

    /** Display only: a stored package name may still carry the Arabic spelling; the stored value is never rewritten. */
    fun displayPackageName(name: String?): String =
        name?.replace(Regex("(?<![\\u0621-\\u064A])برو(?![\\u0621-\\u064A])"), "Pro")?.takeIf { it.isNotEmpty() } ?: ProTravelChrome.tr("رفيق Pro")

    fun computeSubscriptionStatus(sub: SubscriptionDoc?, nowMs: Long): SubscriptionStatus {
        if (sub == null || sub.tier != "pro" || sub.status != "active" || !sub.hasExpiresAt) {
            return SubscriptionStatus(false, "free", 0, false, null, null, ProTravelChrome.tr("الباقة المجانية"))
        }
        val paidEnd = sub.expiresAtMs
        val graceEnd = sub.graceUntilMs
        // 72h is the entitlement ceiling (renewalGraceHours bounds [0,72], default 48 in
        // ProPolicy/entitlements.js): the server grants the configured hours, this accepts
        // up to the max it may ever grant — parity with web proLogic.js, not a second policy.
        val granted = paidEnd != null && graceEnd != null && sub.graceForExpiryMs == paidEnd && graceEnd > paidEnd && graceEnd <= paidEnd + 72 * 3_600_000L
        val expMs = if (granted) graceEnd else paidEnd
        if (expMs == null || expMs <= nowMs) {
            return SubscriptionStatus(false, "expired", 0, false, sub.startsAt?.takeIf { it.isNotEmpty() }, expMs?.let(::iso), displayPackageName(sub.packageName).takeIf { sub.packageName?.isNotEmpty() == true } ?: "Pro")
        }
        val days = maxOf(1L, Math.ceil((expMs - nowMs) / 86_400_000.0).toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val pkg = displayPackageName(if (sub.packageName == "Admin Grant") null else sub.packageName)
        return SubscriptionStatus(true, "pro", days, days <= 7, sub.startsAt?.takeIf { it.isNotEmpty() }, iso(expMs), pkg, granted && paidEnd != null && nowMs >= paidEnd, sub.lastCode ?: "")
    }
}
