package eg.rafeeq.app.mushaf

import eg.rafeeq.app.i18n.WorshipChrome

/**
 * What a long press that selected nothing says to the person who pressed.
 *
 * A press can miss for three different reasons, and the screen used to answer all three with silence: the hit test
 * found no glyph under the finger, the ayah meta that turns a hit into an ayah never arrived, or the coordinate DB
 * itself is missing. Silence is the worst of the three because the person cannot tell a dead screen from a press
 * that landed a few pixels off (main, 25 Dec, from the frame that proved the press reaches the app).
 *
 * Pure and separate from the composable so the three cases are covered by a test rather than by reading the screen.
 */
object MushafPressFeedback {

    /**
     * The line to show when a press selected nothing, or null when there is nothing to say.
     *
     * [highlightsAvailable] is whether the coordinate DB is on disk; [metaFailed] is whether this page's ayah meta
     * was fetched and failed (as opposed to not being fetched yet - that one is a moment, not a fault).
     */
    fun forMiss(highlightsAvailable: Boolean, metaFailed: Boolean): String? {
        if (!highlightsAvailable) {
            return WorshipChrome.tr("تحديد الآية محتاج بيانات الآيات، ومش قادرين ننزّلها دلوقتي.")
        }
        if (metaFailed) {
            // Fetched and failed: waiting will not bring it, so the person is told which failure this is instead of
            // pressing a page that answers nothing.
            return WorshipChrome.tr("بيانات آيات الصفحة مش وصلت، فمش قادرين نحدد. افتح الصفحة تاني أو جرّب بعد شوية.")
        }
        // The DB is here and so is the meta: the finger landed on the page's blank paper. That stays a deliberate
        // miss with no line - there is no ayah there to answer for (the rule this screen already carried).
        return null
    }
}
