package eg.rafeeq.app.profile

/**
 * Pure account-deletion request logic, extracted for testing without
 * touching ProfileLane. The lane supplies its real http/token; tests
 * supply fakes. Same action the web uses: delete_account.
 */
object AccountDeletionRequest {
    const val PATH = "/api/account"
    const val ACTION = "delete_account"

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
            "طلب حذف الحساب اتبعت للسيرفر وهيتنفذ على الحساب والبيانات المرتبطة بيه. لو ما وصلكش تأكيد، كمّل من صفحة حذف الحساب أو بالإيميل."
        else
            "الحساب نفسه على السيرفر لسه موجود، لأن الطلب ما وصلوش. كمّل الطلب من صفحة حذف الحساب أو ابعته بالإيميل من بريدك."
}
