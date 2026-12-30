package eg.rafeeq.app.profile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveToPlayTest {
    @Test fun onlyTheSiteBuildIsSentToPlay() {
        assertTrue(MoveToPlay.shows(playBuild = false))
        assertFalse(MoveToPlay.shows(playBuild = true))
    }

    @Test fun onlyAPhoneWithoutPlayMaySkip() {
        assertTrue(MoveToPlay.canSkip(hasPlayStore = false))
        assertFalse(MoveToPlay.canSkip(hasPlayStore = true))
    }
}
