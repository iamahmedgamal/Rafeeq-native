package eg.rafeeq.app.pro

import eg.rafeeq.app.i18n.ProTravelChrome

import eg.rafeeq.app.core.AuthState
import eg.rafeeq.app.core.Http
import org.json.JSONObject
import java.time.Instant

/**
 * Manual/promo code redemption, the web contract verbatim (`redeemPromoCode` in
 * `src/utils/pro.js` + `api/promo.js` action "redeem"):
 *
 *  - POST /api/promo {action:"redeem", code} with the signed-in user's Bearer
 *    token. The server owns every gate: verified account, per-account rate
 *    limit, code active/not paused/not revoked, start/expiry window, max uses,
 *    one redemption per account. Nothing here grants Pro locally.
 *  - A 200 whose body does not say ok with a real expiry is NOT an activation
 *    (web `assertPromoActivation`): the screen must never announce a plan the
 *    server did not apply.
 */
object PromoRedeemLogic {

    /** Same cleaning the server applies, so what the user typed is what is looked up. */
    fun cleanCode(raw: String): String =
        raw.trim().uppercase().replace(Regex("[^A-Z0-9_-]"), "")

    fun body(code: String): JSONObject = JSONObject()
        .put("action", "redeem")
        .put("code", cleanCode(code))

    /** RedeemResult on a proven activation; throws the server's Arabic refusal otherwise. */
    fun parse(result: JSONObject?, nowMs: Long = System.currentTimeMillis()): RedeemResult {
        if (result == null) throw IllegalStateException(SubscriptionLogic.REDEEM_FAILED)
        if (!result.optBoolean("ok", false)) {
            throw IllegalStateException(
                result.optString("error").ifBlank { SubscriptionLogic.REDEEM_FAILED }
            )
        }
        val expiresAt = result.optString("expiresAt")
        val parsed = try { Instant.parse(expiresAt) } catch (e: Exception) { null }
        // An expiry already in the past is not an activation, whatever ok says.
        if (parsed == null || parsed.toEpochMilli() <= nowMs - 5 * 60_000L) {
            throw IllegalStateException(ProTravelChrome.tr("الكود ما اتفعّلش على السيرفر (مفيش تاريخ صلاحية). جرّب تاني."))
        }
        return RedeemResult(result.optString("packageName").ifBlank { null }, expiresAt)
    }
}

class HttpPromoRedeemer(
    private val http: Http,
    private val auth: AuthState,
) : PromoRedeemer {

    override suspend fun redeem(code: String): RedeemResult {
        val clean = PromoRedeemLogic.cleanCode(code)
        if (clean.length < 4 || clean.length > 32) {
            throw IllegalStateException(ProTravelChrome.tr("صيغة الكود غير صحيحة"))
        }
        val user = auth.user
        if (user?.uid.isNullOrBlank() || user?.email.isNullOrBlank()) {
            throw IllegalStateException(ProTravelChrome.tr("سجّل الدخول بحساب جوجل الأول عشان تفعّل الكود"))
        }
        val token = auth.idToken()
        if (token.isNullOrBlank()) {
            throw IllegalStateException(ProTravelChrome.tr("سجّل الدخول بحساب جوجل الأول عشان تفعّل الكود"))
        }
        val result = try {
            http.postJson(
                "/api/promo", PromoRedeemLogic.body(clean),
                mapOf("Authorization" to "Bearer $token"),
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return PromoRedeemLogic.parse(result)
    }
}
