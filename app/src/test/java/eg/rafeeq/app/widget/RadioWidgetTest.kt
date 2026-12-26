package eg.rafeeq.app.widget

import eg.rafeeq.app.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * The Quran-radio widget's brain and its wiring, proved here rather than by reading it.
 *
 * The frame tests cover what the card says for every state the player can be in; the wiring
 * tests guard the defects this line has already shipped once — a widget that existed but was
 * never registered (so it never appeared in the picker), and a card that claimed a state the
 * audio was not in. The indicator is a recitation's position and is never drawn for the live
 * stream, which has no position to show.
 */
class RadioWidgetTest {

    @Before
    fun arabic() {
        Strings.lang = "ar"
    }

    private fun read(path: String): String {
        val candidates = listOf(File(path), File("app/$path"), File("../app/$path"))
        val file = candidates.firstOrNull { it.isFile }
        assertTrue("missing $path (tried ${candidates.map { it.path }})", file != null)
        return file!!.readText()
    }

    @Test fun onlyTheWaitingCardIsMarkedIdle() {
        // A field, not a sentence: the provider names the chosen reciter on the idle card, and that used to be
        // decided by comparing the sub line against «اضغط تشغّل البث» - a wording change would have turned the
        // state into another one without a compile error.
        assertTrue("the card waiting for a tap is the idle one", RadioWidgetLogic.frame(RadioWidgetState()).idle)
        assertFalse(RadioWidgetLogic.frame(RadioWidgetState(live = true, liveTitle = "سورة الكهف")).idle)
        assertFalse(RadioWidgetLogic.frame(RadioWidgetState(loading = true, liveTitle = "سورة الكهف")).idle)
        assertFalse(RadioWidgetLogic.frame(RadioWidgetState(failed = "تعذر تشغيل البث")).idle)
    }

    @Test fun theIdleCardOffersTheLiveStream() {
        val frame = RadioWidgetLogic.frame(RadioWidgetState())
        assertEquals("إذاعة القرآن الكريم من القاهرة", frame.name)
        assertEquals("اضغط تشغّل البث", frame.sub)
        assertEquals(RadioWidgetAction.PLAY, frame.action)
        assertEquals(RadioWidgetLogic.GLYPH_PLAY, frame.glyph)
        assertEquals(RadioWidgetIndicator.NONE, frame.indicator)
    }

    @Test fun onlyFreshPendingStartsCanBeCancelled() {
        val start = 100_000L
        val window = 25_000L
        assertEquals(false, RadioWidgetLogic.pendingAt(start, 0L, window))
        assertEquals(false, RadioWidgetLogic.pendingAt(start - 1, start, window))
        assertEquals(true, RadioWidgetLogic.pendingAt(start, start, window))
        assertEquals(true, RadioWidgetLogic.pendingAt(start + window - 1, start, window))
        assertEquals(false, RadioWidgetLogic.pendingAt(start + window, start, window))
    }

    @Test fun aStartInFlightCanBeCancelled() {
        val frame = RadioWidgetLogic.frame(RadioWidgetState(loading = true))
        assertEquals(RadioWidgetAction.CANCEL, frame.action)
        assertEquals(RadioWidgetLogic.GLYPH_CANCEL, frame.glyph)
        assertEquals(RadioWidgetIndicator.NONE, frame.indicator)
        assertEquals(0, frame.progress)
    }

    @Test fun theLiveStreamNeverShowsAPositionBar() {
        val frame = RadioWidgetLogic.frame(
            RadioWidgetState(live = true, radio = true, liveTitle = RadioWidgetLogic.RADIO_NAME)
        )
        assertEquals(RadioWidgetLogic.RADIO_NAME, frame.name)
        assertEquals(RadioWidgetAction.STOP, frame.action)
        // A stream has no length: a bar here would be a bar that lies.
        assertEquals(RadioWidgetIndicator.NONE, frame.indicator)
        assertEquals(0, frame.progress)
    }

    @Test fun aLiveStreamWithoutATitleStillNamesTheRadio() {
        val frame = RadioWidgetLogic.frame(RadioWidgetState(live = true, radio = true))
        assertEquals("إذاعة القرآن الكريم من القاهرة", frame.name)
    }

    @Test fun aPlayingSurahShowsItsNameAndPosition() {
        val state = RadioWidgetState(
            live = true,
            liveTitle = "الكهف",
            positionMs = 60_000,
            durationMs = 240_000
        )
        val frame = RadioWidgetLogic.frame(state)
        assertEquals("الكهف", frame.name)
        assertEquals(RadioWidgetAction.STOP, frame.action)
        assertEquals(RadioWidgetIndicator.PROGRESS, frame.indicator)
        assertEquals(250, frame.progress)
    }

    @Test fun pausedRecitationRemainsTheSameAndCanResume() {
        val frame = RadioWidgetLogic.frame(RadioWidgetState(paused = true, liveTitle = "الكهف", positionMs = 60000, durationMs = 240000))
        assertEquals(RadioWidgetAction.RESUME, frame.action)
        assertEquals("الكهف", frame.name)
        assertEquals(250, frame.progress)
        val radio = RadioWidgetLogic.frame(RadioWidgetState(paused = true, radio = true))
        assertEquals(RadioWidgetAction.RESUME, radio.action)
        assertEquals(RadioWidgetIndicator.NONE, radio.indicator)
        val pending = RadioWidgetLogic.frame(RadioWidgetState(loading = true, liveTitle = "الكهف"))
        assertEquals("الكهف", pending.name)
        assertEquals(RadioWidgetAction.CANCEL, pending.action)
    }

    @Test fun aSurahWithNoKnownLengthShowsNoBarYet() {
        val frame = RadioWidgetLogic.frame(RadioWidgetState(live = true, liveTitle = "الكهف"))
        assertEquals(RadioWidgetIndicator.NONE, frame.indicator)
        assertEquals(0, frame.progress)
    }

    @Test fun aPositionPastTheEndNeverOverflowsTheBar() {
        val state = RadioWidgetState(live = true, positionMs = 300_000, durationMs = 240_000)
        assertEquals(RadioWidgetLogic.BAR_MAX, RadioWidgetLogic.progressOf(state))
    }

    @Test fun aFailureSaysWhatThePlayerSaid() {
        val frame = RadioWidgetLogic.frame(
            RadioWidgetState(failed = "تعذر تشغيل البث حالياً — تأكد من الاتصال بالإنترنت وجرّب بعد شوية.")
        )
        assertEquals("تعذر تشغيل البث حالياً — تأكد من الاتصال بالإنترنت وجرّب بعد شوية.", frame.sub)
        assertEquals(RadioWidgetAction.PLAY, frame.action)
        assertEquals(RadioWidgetIndicator.NONE, frame.indicator)
    }

    @Test fun theWidgetIsRegisteredInTheManifest() {
        val manifest = read("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains(".widget.RadioWidgetProvider"))
        assertTrue(manifest.contains("@xml/rafeeq_widget_radio_info"))
        assertTrue(manifest.contains("@string/widget_radio_label"))
    }

    @Test fun thePickerInfoCarriesADescriptionAndAPreview() {
        val info = read("src/main/res/xml/rafeeq_widget_radio_info.xml")
        assertTrue(info.contains("android:description"))
        assertTrue(info.contains("android:previewLayout"))
        assertTrue(info.contains("@layout/rafeeq_widget_radio"))
        val strings = read("src/main/res/values/strings_widget.xml")
        assertTrue(strings.contains("widget_radio_label"))
        assertTrue(strings.contains("widget_radio_description"))
    }

    @Test fun theLayoutCarriesEveryFieldTheProviderDraws() {
        val layout = read("src/main/res/layout/rafeeq_widget_radio.xml")
        for (id in listOf(
            "widget_radio_root", "widget_radio_title", "widget_radio_main",
            "widget_radio_sub", "widget_radio_btn", "widget_radio_progress"
        )) {
            assertTrue("layout misses $id", layout.contains("@+id/$id"))
        }
        // The indicator is the same gold bar the prayer widget uses, not a new one.
        assertTrue(layout.contains("@drawable/rafeeq_widget_progress"))
    }

    @Test fun theButtonStartsTheSameStreamAndPlayerTheAppUses() {
        val provider = read("src/main/java/eg/rafeeq/app/widget/RadioWidgetProvider.kt")
        assertTrue(provider.contains("WorshipData.RADIO_FALLBACKS"))
        assertTrue(provider.contains("ListenPlayback.obtain"))
        assertTrue(provider.contains("radio = true"))
        assertTrue(provider.contains("ListenPlaybackService.start"))
        assertTrue(provider.contains("ListenPlaybackService.stop"))
        // The same server walk the screen does: one dead edge host must not look like a dead widget.
        assertTrue(provider.contains("attemptsLeft"))
    }

    @Test fun aStopAnywhereReachesTheCard() {
        val service = read("src/main/java/eg/rafeeq/app/worship/ui/ListenPlaybackService.kt")
        assertTrue(service.contains("RadioWidgetProvider.refreshAll"))
    }

    @Test fun thePlayerAnswersTheIndicator() {
        val player = read("src/main/java/eg/rafeeq/app/worship/ui/MediaListenPlayer.kt")
        assertTrue(player.contains("val positionMs"))
        assertTrue(player.contains("val durationMs"))
    }
}
