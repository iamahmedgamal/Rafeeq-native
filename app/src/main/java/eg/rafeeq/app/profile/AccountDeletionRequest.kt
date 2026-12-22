package eg.rafeeq.app.profile

import eg.rafeeq.app.i18n.HomeProfileChrome

/**
 * Pure account-deletion request logic, extracted for testing without
 * touching ProfileLane. The lane supplies its real http/token; tests
 * supply fakes. Queue actions: request now, execution after 7 days, cancel until then.
 */
object AccountDeletionRequest {
    const val PATH = "/api/account"
    const val ACTION = "request_deletion"
    const val CANCEL_ACTION = "cancel_deletion"
    const val STATUS_ACTION = "deletion_status"

    /**
     * Sends the request with the signed-in token. Returns true only
     * when the server confirms ok; any failure (no token, exception,
     * non-ok) returns false so the UI never claims success it did
     * not get — the two states Play cares about.
     */
    suspend fun send(
        token: suspend () -> String?,
        post: suspend (path: String, action: String, headers: Map<String, String>) -> Boolean,
    ): Boolean {
        val tok = try { token() } catch (e: Exception) { null } ?: return false
        if (tok.isBlank()) return false
        return try {
            post(PATH, ACTION, mapOf("Authorization" to "Bearer $tok"))
        } catch (e: Exception) {
            false
        }
    }

    /**
     * The two other calls the lane used to write inline: reading the request's state, and cancelling it.
     *
     * Same rule as [send] - the token is read here, a failure is a failure, and the caller is never told a
     * request went through when it did not. The lane supplies its own http; tests supply fakes.
     */
    suspend fun post(
        action: String,
        token: suspend () -> String?,
        body: org.json.JSONObject = org.json.JSONObject(),
        http: suspend (path: String, body: org.json.JSONObject, headers: Map<String, String>) -> org.json.JSONObject?,
    ): org.json.JSONObject? {
        val tok = try { token() } catch (e: Exception) { null } ?: return null
        if (tok.isBlank()) return null
        return try {
            http(PATH, body.put("action", action), mapOf("Authorization" to "Bearer $tok"))
        } catch (e: Exception) {
            null
        }
    }

    /** The request object as the server reports it, or null when there is none / the read failed. */
    suspend fun status(
        token: suspend () -> String?,
        http: suspend (path: String, body: org.json.JSONObject, headers: Map<String, String>) -> org.json.JSONObject?,
    ): org.json.JSONObject? = post(STATUS_ACTION, token, org.json.JSONObject(), http)?.optJSONObject("request")

    /** The delete request itself: recorded now, executed after seven days, cancellable until then. */
    suspend fun request(
        token: suspend () -> String?,
        http: suspend (path: String, body: org.json.JSONObject, headers: Map<String, String>) -> org.json.JSONObject?,
    ): org.json.JSONObject? = post(
        ACTION, token,
        // No vaultDecision: the encrypted Drive backup belongs to the person's Google account, the server cannot
        // reach it, and the request must not carry a promise nothing can keep.
        org.json.JSONObject().put("confirm", true).put("source", "app"),
        http,
    )

    /** Cancelling before execution. True only when the server confirmed it. */
    suspend fun cancel(
        token: suspend () -> String?,
        http: suspend (path: String, body: org.json.JSONObject, headers: Map<String, String>) -> org.json.JSONObject?,
    ): Boolean = post(CANCEL_ACTION, token, org.json.JSONObject(), http)?.optBoolean("ok") == true

    fun outcomeTextAr(requestSent: Boolean): String =
        if (requestSent)
            HomeProfileChrome.tr("طلبك مسجل، هيتنفذ بعد 7 أيام، وتقدر تلغيه لحد يوم التنفيذ من هنا أو من الموقع.")
        else
            HomeProfileChrome.tr("الطلب ما اتسجلش، وحسابك زي ما هو. حاول تاني أو كمّل من صفحة حذف الحساب.")
}
