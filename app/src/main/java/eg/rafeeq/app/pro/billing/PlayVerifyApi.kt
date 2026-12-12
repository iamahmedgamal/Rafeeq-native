package eg.rafeeq.app.pro.billing

import eg.rafeeq.app.core.Http
import org.json.JSONObject

/**
 * The one call that turns a Play purchase into a Rafeeq entitlement.
 *
 * `POST /api/promo` with `action: play_verify` and the Firebase ID token. The server asks Google, checks the product
 * against its allow-list, binds the token to this account, writes `subscriptions/{uid}` and acknowledges. Nothing is
 * granted here: this only reports what the server said, and [EntitlementStore] then reads the server record like every
 * other screen does.
 *
 * The status code is the answer, which is why the seam carries it: 409 means "this token belongs to another account"
 * and 503 means "ask again", and a body-only call cannot tell them apart.
 */
class PlayVerifyApi(
    private val http: Http,
    private val idToken: suspend () -> String?,
) {
    suspend fun verify(purchase: OwnedPurchase): VerifyResult {
        val token = idToken()
            ?: return VerifyResult.Rejected(CODE_SIGN_IN, SIGN_IN_AR)
        val body = JSONObject()
            .put("action", "play_verify")
            .put("purchaseToken", purchase.purchaseToken)
        val reply = try {
            http.postJsonForStatus(
                "/api/promo", body,
                mapOf("Authorization" to "Bearer $token", "Content-Type" to "application/json"),
            )
        } catch (e: Exception) {
            // A connection failure is not a refusal: the token stays unverified and refundable.
            return VerifyResult.Unreachable(UNREACHABLE_AR)
        } ?: return VerifyResult.Unreachable(UNREACHABLE_AR)

        val json = reply.body
        return when (reply.status) {
            200 -> if (json?.optBoolean("ok") == true) VerifyResult.Verified else VerifyResult.Unreachable(UNREACHABLE_AR)
            401 -> VerifyResult.Rejected(CODE_SIGN_IN, SIGN_IN_AR)
            403 -> VerifyResult.Rejected(json?.optString("code").orEmpty().ifBlank { CODE_SIGN_IN }, SIGN_IN_AR)
            400 -> VerifyResult.Rejected(
                json?.optString("reason").orEmpty().ifBlank { CODE_NOT_PRO },
                json?.optString("error").orEmpty().ifBlank { NOT_PRO_AR },
            )
            // Google could not confirm the token (404/410) or the call failed (503): not a refusal, ask again later.
            404, 410, 503 -> VerifyResult.Unreachable(RETRY_AR)
            409 -> when {
                // Two different 409s share the code: "already bound to another account" is final, a write conflict is
                // not. The body is the only thing that separates them, so an unrecognised 409 is treated as retryable
                // rather than as a refusal that would tell a paying customer their purchase is not theirs.
                json?.optString("code").orEmpty() == CODE_BOUND -> VerifyResult.Rejected(CODE_BOUND, BOUND_AR)
                json?.optString("error").orEmpty().contains("حساب") -> VerifyResult.Rejected(CODE_BOUND, BOUND_AR)
                else -> VerifyResult.Unreachable(RETRY_AR)
            }
            else -> VerifyResult.Unreachable(RETRY_AR)
        }
    }

    private companion object {
        const val CODE_SIGN_IN = "login_required"
        const val CODE_NOT_PRO = "not_active"
        const val CODE_BOUND = "bound_elsewhere"

        const val SIGN_IN_AR = "سجّل دخولك بحساب رفيق الأول، وبعدها نقدر نتأكد من الاشتراك."
        const val NOT_PRO_AR = "الاشتراك ده مش اشتراك رفيق Pro ساري. لو دفعت فعلًا، كلّم الدعم."
        const val BOUND_AR = "الاشتراك ده مربوط بحساب تاني."
        const val RETRY_AR = "معرفناش نتأكد من الاشتراك دلوقتي. جرّب «استعادة المشتريات» بعد شوية."
        const val UNREACHABLE_AR = "معرفناش نوصل للسيرفر عشان نتأكد من الاشتراك. جرّب تاني."
    }
}
