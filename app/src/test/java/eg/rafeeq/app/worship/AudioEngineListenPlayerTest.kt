package eg.rafeeq.app.worship

import eg.rafeeq.app.worship.ui.AudioEngineListenPlayer
import eg.rafeeq.app.worship.ui.ListenCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The listen tab used to render with SilentPlayer, whose play() is an empty body: the button did nothing and said
 * nothing. These pin the adapter that replaced it - a start that works, a start that refuses, and a stop.
 */
class AudioEngineListenPlayerTest {

    private class FakeEngine(private val starts: Boolean) : AudioEngine {
        var playedUrls: List<String>? = null
        var stopped = false
        override fun play(urls: List<String>, onEnded: () -> Unit, onError: (String) -> Unit): Boolean {
            playedUrls = urls
            if (!starts) onError("")
            return starts
        }
        override fun pause() {}
        override fun stop() { stopped = true }
    }

    @Test fun aStartThatWorksReportsPlaying() {
        val engine = FakeEngine(starts = true)
        val player = AudioEngineListenPlayer(engine)
        player.play("https://example.test/surah.mp3", "الفاتحة")
        assertEquals("the stream URL reaches the engine", listOf("https://example.test/surah.mp3"), engine.playedUrls)
        assertTrue("the button must show it is playing", player.playing)
    }

    @Test fun aRefusedStartSaysSoInsteadOfStayingSilent() {
        val engine = FakeEngine(starts = false)
        val player = AudioEngineListenPlayer(engine)
        val errors = mutableListOf<String>()
        player.play("https://example.test/surah.mp3", "الفاتحة") { errors += it }
        assertFalse("nothing is playing", player.playing)
        assertEquals("the person is told why nothing plays", listOf(ListenCopy.SURAH_PLAY_FAILED), errors)
    }

    @Test fun stopStopsTheEngineAndClearsTheState() {
        val engine = FakeEngine(starts = true)
        val player = AudioEngineListenPlayer(engine)
        player.play("https://example.test/surah.mp3", "الفاتحة")
        player.stop()
        assertTrue("the engine is stopped", engine.stopped)
        assertFalse("the button goes back to idle", player.playing)
    }
}
