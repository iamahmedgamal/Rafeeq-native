package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.TransitServicesChrome

/**
 * The departure-filter summary line: «القيام بعد 14:30» when a time is set, «القيام: أي وقت» when it is not.
 *
 * The bus board and the train board each wrote this rule out by hand, and they had drifted: the train board
 * wraps the time in `ltr` so the digits keep their order inside the Arabic sentence, the bus board did not.
 * The wording now lives here once, and each caller passes how it wants the time rendered — so unifying the
 * sentence changes nothing on either screen, and a fix to the bidi handling has one place to land.
 */
object DepartAfterText {
    fun label(afterMinutes: Int?, time: (Int) -> String): String =
        if (afterMinutes != null) TransitServicesChrome.tr("القيام بعد {time}", mapOf("time" to time(afterMinutes)))
        else TransitServicesChrome.tr("القيام: أي وقت")
}
