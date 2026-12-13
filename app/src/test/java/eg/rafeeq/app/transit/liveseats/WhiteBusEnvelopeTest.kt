package eg.rafeeq.app.transit.liveseats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The three things that made the first real call return nothing, each pinned to the shape the site actually
 * answered on 2026-12-12: the per-install update URI, the JSON envelope with its \uXXXX Arabic, and the
 * «40 مقعد متاح» wording. The page itself is not fetched here.
 */
class WhiteBusEnvelopeTest {

    private val date = LocalDate.of(2026, 12, 13)

    @Test
    fun theUpdateUriComesFromThePageAndNotFromAGuess() {
        val page = """<script>livewireScriptConfig = {"csrf":"abc","uri":"https:\/\/whitebusegypt.com\/livewire-38be3c52\/update","locale":"ar"}</script>"""
        assertEquals("https://whitebusegypt.com/livewire-38be3c52/update", WhiteBusLiveNormalizers.updateUri(page))
        assertNull("a page without the config is a shape change, not an empty answer", WhiteBusLiveNormalizers.updateUri("<html></html>"))
    }

    @Test
    fun theHtmlComesOutOfTheEnvelopeWithItsArabicDecoded() {
        // The real body: components[0].effects.html, every Arabic character a \uXXXX escape, returns [null].
        val envelope = """{"components":[{"snapshot":"{}","effects":{"returns":[null],"html":"<div class=\u0022card\u0022>\u0022\u0032\u0032:30\u0022 40 \u0645\u0642\u0639\u062f \u0645\u062a\u0627\u062d</div>","partials":[]}}],"assets":[]}"""
        val html = WhiteBusLiveNormalizers.htmlFromEnvelope(envelope)
        assertTrue("the Arabic is decoded, not left as escapes", html.contains("مقعد متاح"))
        assertTrue("the tags are still there for the parser to strip", html.contains("<div"))
    }

    @Test
    fun theCardWordingIsSeatsAvailable() {
        val html = """<div class="trip"><span>22:30</span><span>رمسيس ← الأقصر</span><span>40 مقعد متاح</span></div>"""
        val trips = WhiteBusLiveNormalizers.parseSeatsHtml(html, date, "رمسيس", "الأقصر")
        assertEquals(1, trips.size)
        assertEquals(40, trips.first().seatsLeft)
        assertEquals("${date}T22:30:00", trips.first().departAt)
    }

    @Test
    fun theOlderWordingStillReadsAndAPageWithNoCountIsAnEmptyAnswer() {
        val older = """<div><span>18:00</span><span>3 مقعد متبق</span></div>"""
        assertEquals(3, WhiteBusLiveNormalizers.parseSeatsHtml(older, date, "أ", "ب").first().seatsLeft)
        assertTrue(WhiteBusLiveNormalizers.parseSeatsHtml("<div>لا رحلات</div>", date, "أ", "ب").isEmpty())
    }
}
