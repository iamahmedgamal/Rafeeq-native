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

    fun outcomeTextAr(requestSent: Boolean): String =
        if (requestSent)
            HomeProfileChrome.tr("طلبك مسجل، هيتنفذ بعد 7 أيام، وتقدر تلغيه لحد يوم التنفيذ من هنا أو من الموقع.")
        else
            HomeProfileChrome.tr("الطلب ما اتسجلش، وحسابك زي ما هو. حاول تاني أو كمّل من صفحة حذف الحساب.")
}
