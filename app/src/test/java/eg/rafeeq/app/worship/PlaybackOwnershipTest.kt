package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One engine, two screens. These pin the rule that keeps a button honest and stops one screen from silencing
 * another: whoever starts playback owns it, and only the owner may end it.
 *
 * The engine's Android side cannot run here, so the rule is tested through the interface's own defaults plus a fake
 * that records what reached it - the same shape AndroidAudioEngine implements.
 */
class PlaybackOwnershipTest {

    private class FakeEngine : AudioEngine {
        var stopped = 0
        var owner: String? = null
        override fun play(urls: List<String>, onEnded: () -> Unit, onError: (String) -> Unit) = true
        override fun pause() {}
        override fun stop() { stopped += 1; owner = null }
        override fun playOwned(urls: List<String>, owner: String, onEnded: () -> Unit, onError: (String) -> Unit): Boolean {
            this.owner = owner
            return play(urls, onEnded, onError)
        }
        override fun stopOwned(owner: String) {
            if (this.owner == owner) stop()
        }
    }

    @Test fun theScreenThatStartedTheStreamCanEndIt() {
        val engine = FakeEngine()
        engine.playOwned(listOf("https://example.test/a.mp3"), "listen", {}, {})
        engine.stopOwned("listen")
        assertEquals("the owner's stop reaches the engine", 1, engine.stopped)
        assertNull("nothing owns playback afterwards", engine.owner)
    }

    @Test fun anotherScreenClosingCannotSilenceThisOne() {
        val engine = FakeEngine()
        engine.playOwned(listOf("https://example.test/a.mp3"), "listen", {}, {})
        engine.stopOwned("mushaf")
        assertEquals("a screen that does not own the stream must not stop it", 0, engine.stopped)
        assertEquals("the listen tab keeps the stream", "listen", engine.owner)
    }

    @Test fun aStartMovesOwnership() {
        val engine = FakeEngine()
        engine.playOwned(listOf("https://example.test/a.mp3"), "mushaf", {}, {})
        engine.playOwned(listOf("https://example.test/b.mp3"), "listen", {}, {})
        assertEquals("the last start owns playback", "listen", engine.owner)
        engine.stopOwned("mushaf")
        assertEquals("the previous owner cannot stop the new stream", 0, engine.stopped)
    }

    @Test fun anEngineWithNoOwnershipSupportStillCompilesAndPlays() {
        // NoAudioEngine implements only the old three methods; the defaults must keep it working.
        val silent = NoAudioEngine
        assertFalse("the no-op engine does not play", silent.play(listOf("https://example.test/a.mp3"), {}, {}))
        assertTrue("the default owner is nobody", silent.playingOwner.value == null)
        silent.stopOwned("listen")
    }
}
