package eg.rafeeq.app.util

/**
 * What a failure is allowed to say to a person, ported verbatim from
 * `src/utils/failureText.js` on branch `integration/dec10` (head 709b194f,
 * commit 1025032e "failureText: one rule on 78 sites").
 *
 * A network call that cannot reach the server throws an English string —
 * "Failed to fetch", "Load failed", "NetworkError when attempting to fetch
 * resource" — and showing that in an Arabic app leaves the user staring at
 * English they cannot act on. The same goes for "undefined" and
 * "Unknown error".
 *
 * The rule: a failure the person sees is a sentence in their language that
 * says what happened and what to do next. A message the server wrote in
 * Arabic is the most useful thing we have, so it is kept as it is.
 */
object FailureText {

    private val NETWORK = Regex(
        "failed to fetch|networkerror|network error|load failed|fetch failed|" +
            "network request failed|net::err|err_internet|err_network|err_connection|" +
            "timed? ?out|timeout|econn|socket|offline|dns",
        RegexOption.IGNORE_CASE
    )
    private val NOTHING_USEFUL = Regex("^$|^undefined$|^null$|\\[object|unknown|غير معروف", RegexOption.IGNORE_CASE)

    const val OFFLINE_AR = "ما قدرناش نوصل بالسيرفر. اتأكد من النت وجرّب تاني — مفيش حاجة اتسجلت."
    const val OFFLINE_EN = "We could not reach the server. Check your connection and try again — nothing was saved."

    /**
     * Turns a thrown [error] (a [Throwable], a message string, or anything
     * else) into the sentence the user sees. [fallback] is the caller's own
     * sentence for the "something went wrong" case; without one the generic
     * Arabic sentence is used.
     */
    fun failureText(error: Any?, lang: String = "ar", fallback: String = ""): String {
        val en = lang == "en"
        val raw = when (error) {
            null -> ""
            is Throwable -> (error.message ?: "").trim()
            else -> error.toString().trim()
        }
        if (NETWORK.containsMatchIn(raw)) return if (en) OFFLINE_EN else OFFLINE_AR
        // The server speaks Arabic to the app; that sentence already says what happened.
        if (raw.any { it in '\u0600'..'\u06FF' }) return raw
        if (NOTHING_USEFUL.containsMatchIn(raw)) {
            return fallback.ifEmpty { if (en) "Something went wrong and nothing was saved. Try again." else "حصل خطأ والطلب ما اتسجلش. جرّب تاني." }
        }
        return fallback.ifEmpty { if (en) "It did not go through. Try again." else "العملية ما تمتش. جرّب تاني." }
    }
}
