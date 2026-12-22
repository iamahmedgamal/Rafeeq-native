package eg.rafeeq.app.pro.billing

import eg.rafeeq.app.core.AuthState
import eg.rafeeq.app.core.Http
import eg.rafeeq.app.i18n.ProTravelChrome
import org.json.JSONObject
import java.time.Instant

data class PlayVerifyResult(
    val expiresAt: String,
    val productId: String?,
    val ackPending: Boolean,
    val test: Boolean,
)

/**
 * Client half of POST /api/promo {action:"play_verify"}.
 * Mirrors `src/utils/playBilling.js` and `api/promo.js` verbatim:
 *  - Server owns verification against Google Play Android Publisher API v3.
 *  - Client never invents or assumes a Pro expiry when the server fails.
 */
object PlayVerifyLogic {

    fun body(purchaseToken: String, productId: String? = null): JSONObject {
        val obj = JSONObject()
            .put("action", "play_verify")
            .put("purchaseToken", purchaseToken.trim())
        val cleanProduct = productId?.trim().orEmpty()
        if (cleanProduct.isNotEmpty()) obj.put("productId", cleanProduct)
        return obj
    }

    /** Returns verified server expiry, or throws the server's Arabic message on refusal. */
    fun parse(result: JSONObject?, fallbackProductId: String? = null, nowMs: Long = System.currentTimeMillis()): PlayVerifyResult {
        if (result == null) {
            throw IllegalStateException(
                ProTravelChrome.tr("تعذر التأكد من الاشتراك من السيرفر. جرّب «استرجاع المشتريات» بعد شوية.")
            )
        }
        if (!result.optBoolean("ok", false)) {
            throw IllegalStateException(
                result.optString("error").ifBlank {
                    ProTravelChrome.tr("الاشتراك مش فعّال حالياً على جوجل بلاي.")
                }
            )
        }
        val expiresAt = result.optString("expiresAt").trim()
        val parsed = try { Instant.parse(expiresAt) } catch (_: Exception) { null }
        if (parsed == null || parsed.toEpochMilli() <= nowMs - 5 * 60_000L) {
            throw IllegalStateException(
                ProTravelChrome.tr("الاشتراك ما اتفعّلش على السيرفر (مفيش تاريخ صلاحية). جرّب «استرجاع المشتريات».")
            )
        }
        return PlayVerifyResult(
            expiresAt = expiresAt,
            productId = result.optString("playProductId").ifBlank { fallbackProductId },
            ackPending = result.optBoolean("ackPending", false),
            test = result.optBoolean("test", false),
        )
    }
}

class HttpPlayVerifier(
    private val http: Http,
    private val auth: AuthState,
) {
    suspend fun verify(purchaseToken: String, productId: String? = null): PlayVerifyResult {
        val cleanToken = purchaseToken.trim()
        if (cleanToken.length < 20) {
            throw IllegalStateException(ProTravelChrome.tr("بيانات الشراء غير صحيحة"))
        }
        val user = auth.user
        if (user?.uid.isNullOrBlank() || user?.email.isNullOrBlank()) {
            throw IllegalStateException(ProTravelChrome.tr("سجّل الدخول بحساب جوجل الأول عشان نربط اشتراكك بحسابك"))
        }
        val idToken = auth.idToken()
        if (idToken.isNullOrBlank()) {
            throw IllegalStateException(ProTravelChrome.tr("سجّل الدخول بحساب جوجل الأول عشان نربط اشتراكك بحسابك"))
        }
        val result = try {
            http.postJson(
                "/api/promo",
                PlayVerifyLogic.body(cleanToken, productId),
                mapOf("Authorization" to "Bearer $idToken"),
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return PlayVerifyLogic.parse(result, fallbackProductId = productId)
    }
}
