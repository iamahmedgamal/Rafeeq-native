package eg.rafeeq.app.suggestions

import eg.rafeeq.app.products.ProductSheetLogic

/**
 * A barcode the directory could not place, ported from the live web module (`src/utils/barcodeMiss.js`).
 *
 * The report is one row per code, with a counter: every device that reports the same code lands on the same
 * document (its id is the SHA-256 of the digits) and the counter says how many people hit it, so a code fifty
 * people scanned is one line in the review queue, not fifty. Nothing about the person is stored — no uid, no
 * device id.
 *
 * Two rules the web learned the hard way and this keeps:
 *  - the queue only takes a real account, so an anonymous or email-less session is told to sign in instead of
 *    being told the report went somewhere;
 *  - a code this device already sent is not sent again, so a person who rescans the same shelf adds nothing.
 *
 * The write goes through `/api/suggestions` (`action: "barcode_miss"`), not straight to Firestore: a counter can
 * only be moved by the server, and a client that writes the number itself could write any number.
 */
object BarcodeMissQueue {

    /** What a send produced. [RateLimited] carries the server's own count of reports allowed in the window. */
    enum class Outcome { Sent, Already, SignIn, RateLimited, Failed }

    /** The state the unknown-barcode card prints. One mapping, so the call sites cannot drift apart. */
    fun missReportState(outcome: Outcome): String = when (outcome) {
        Outcome.Sent -> "sent"
        Outcome.Already -> "already"
        Outcome.SignIn -> "signin"
        Outcome.RateLimited -> "limit"
        Outcome.Failed -> "failed"
    }

    /**
     * The state for a report the person did not ask for. They pressed nothing, so a failure — or a sign-in
     * prompt, or a rate limit — would be noise about something they never started: the card stays quiet and keeps
     * its one-tap button. Only a send that landed says so.
     */
    fun silentAutoReportState(outcome: Outcome): String {
        val next = missReportState(outcome)
        return if (next == "failed" || next == "signin" || next == "limit") "" else next
    }

    /** A barcode is 8 to 14 digits and nothing else; the code is tested as it was read, never trimmed. */
    fun validCode(code: String?): Boolean = (code ?: "").matches(Regex("^\\d{8,14}$"))

    /** The product name a report carries: one line, trimmed, capped, and nothing at all for a bare number. */
    fun reportName(value: String?): String = ProductSheetLogic.reportName(value)

    /** The name the server stores beside the code, or null when there is nothing worth storing. */
    fun nameFor(value: String?): String? = reportName(value).takeIf { it.isNotEmpty() }

    /** How many codes a device remembers having reported. Legacy `BARCODE_MISS_MAX_REMEMBERED`. */
    const val MAX_REMEMBERED = 200

    /**
     * The codes this device already sent, newest last. Kept in the same sealed preference file and under the same
     * key the product sheet's change report uses (`rfq_bc_miss_sent`), so the two never report the same code from
     * one phone twice.
     */
    fun withRemembered(codes: List<String>, code: String): List<String> =
        (codes.filter { it != code } + code).takeLast(MAX_REMEMBERED)
}
