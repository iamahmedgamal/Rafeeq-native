package eg.rafeeq.app.widget

import eg.rafeeq.app.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * The Quran widget's brain and its wiring, proved here rather than by reading it.
 *
 * The frame tests cover what the card says for every state the player can be in; the wiring
 * tests guard the two defects this line has already shipped once — a widget that existed but
 * was never registered (so it never appeared in the picker), and a card that claimed a state
 * the audio was not in.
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

    private fun idle() = RadioWidgetState(surahName = "الكهف")

    @Test fun idleCardOffersTheSelectedSurah() {
        val frame = RadioWidgetLogic.frame(idle())
        assertEquals("الكهف", frame.name)
        assertEquals(RadioWidgetAction.PLAY, frame.action)
        assertEquals(RadioWidgetIndicator.NONE, frame.indicator)
        assertEquals(RadioWidgetLogic.GLYPH_PLAY, frame.glyph)
        assertTrue(frame.sub.isNotBlank())
    }

    @Test fun aStartInFlightCanBeCancelled() {
        val frame = RadioWidgetLogic.frame(RadioWidgetState(loading = true, surahName = "الكهف"))
        assertEquals(RadioWidgetAction.CANCEL, frame.action)
        assertEquals(RadioWidgetLogic.GLYPH_CANCEL, frame.glyph)
        // A sweep, not a position: nothing has been heard yet.
        assertEquals(RadioWidgetIndicator.LIVE, frame.indicator)
        assertEquals(0, frame.progress)
    }

    @Test fun aPlayingSurahShowsItsNameAndPosition() {
        val state = RadioWidgetState(
            live = true,
            liveTitle = "الكهف",
            surahName = "الكهف",
            positionMs = 60_000,
            durationMs = 240_000
        )
        val frame = RadioWidgetLogic.frame(state)
        assertEquals("الكهف", frame.name)
        assertEquals(RadioWidgetAction.STOP, frame.action)
        assertEquals(RadioWidgetIndicator.PROGRESS, frame.indicator)
        assertEquals(250, frame.progress)
    }

    @Test fun aPositionPastTheEndNeverOverflowsTheBar() {
        val state = RadioWidgetState(live = true, positionMs = 300_000, durationMs = 240_000)
        assertEquals(RadioWidgetLogic.BAR_MAX, RadioWidgetLogic.progressOf(state))
    }

    @Test fun aLiveStreamSweepsInsteadOfFilling() {
        val frame = RadioWidgetLogic.frame(
            RadioWidgetState(live = true, radio = true, liveTitle = RadioWidgetLogic.RADIO_NAME)
        )
        assertEquals(RadioWidgetLogic.RADIO_NAME, frame.name)
        assertEquals(RadioWidgetAction.STOP, frame.action)
        assertEquals(RadioWidgetIndicator.LIVE, frame.indicator)
    }

    @Test fun aLiveStreamWithoutATitleStillNamesTheRadio() {
        val frame = RadioWidgetLogic.frame(RadioWidgetState(live = true, radio = true))
        assertEquals("إذاعة القرآن الكريم من القاهرة", frame.name)
    }

    @Test fun aFailureSaysWhatThePlayerSaid() {
        val frame = RadioWidgetLogic.frame(
            RadioWidgetState(failed = "تعذر تشغيل التلاوة. تأكد من الإنترنت.", surahName = "الكهف")
        )
        assertEquals("تعذر تشغيل التلاوة. تأكد من الإنترنت.", frame.sub)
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

    @Test fun theProviderDrivesTheSamePlayerAndServiceAsTheApp() {
        val provider = read("src/main/java/eg/rafeeq/app/widget/RadioWidgetProvider.kt")
        assertTrue(provider.contains("ListenPlayback.obtain"))
        assertTrue(provider.contains("ListenPlayback.mark"))
        assertTrue(provider.contains("ListenPlaybackService.start"))
        assertTrue(provider.contains("ListenPlaybackService.stop"))
        assertTrue(provider.contains("WorshipData.surahAudioUrl"))
        // The surah it plays is the one the screen selected, from the same keys.
        assertTrue(provider.contains("\"rafeeq_listen_surah\""))
        assertTrue(provider.contains("\"rafeeq_listen_reciter\""))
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
