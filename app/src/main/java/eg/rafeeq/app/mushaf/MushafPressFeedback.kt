package eg.rafeeq.app.mushaf

import eg.rafeeq.app.i18n.WorshipChrome

/**
 * What a press on the page says when it resolves nothing (main, 25 Dec).
 *
 * The reader has two ways to answer a press with silence, and they are different failures:
 *  - the coordinate DB is not on the device, so no press can map to an ayah at all;
 *  - the DB is there and the press lands on an ayah, but this page's ayah text never arrived, so the hit cannot be
 *    turned into a verse - that is `metaFailed`.
 *
 * The second one is the one that looked like a dead long press on a page opened for the first time without a
 * network. With the bundled pack ([MushafMetaPack]) it should not happen for any of the 604 pages, which is exactly
 * why the state stays in the reader: a page that still has no text must say so instead of swallowing the press.
 *
 * Pure, so a test can pin the words without a screen.
 */
object MushafPressFeedback {

    /** The line to show for a press that resolved nothing, or null when the press simply landed on blank paper. */
    fun forMiss(highlightsAvailable: Boolean, metaFailed: Boolean): String? {
        if (!highlightsAvailable) {
            return WorshipChrome.tr("تحديد الآية محتاج بيانات الآيات — بننزّلها دلوقتي، وبعدها الضغطة هتشتغل.")
        }
        if (metaFailed) {
            return WorshipChrome.tr("الآية اتحددت مكانها، بس نص الآيات على الصفحة دي مش موجود — الضغطة هتشتغل بعد ما النص ينزل.")
        }
        // The DB is on the device and the page has its text: a press that resolved nothing landed on blank paper,
        // and there is nothing to explain.
        return null
    }
}
