package eg.rafeeq.app.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {
    private val r = WhatsNew.RELEASE

    @Test
    fun shownOnceAfterTheUpdate() {
        assertTrue(WhatsNew.shouldShow(r, seenBuild = null, freshInstall = false))
        assertTrue(WhatsNew.shouldShow(r, seenBuild = r - 1, freshInstall = false))
        assertFalse(WhatsNew.shouldShow(r, seenBuild = r, freshInstall = false))
        assertFalse(WhatsNew.shouldShow(r + 3, seenBuild = r + 1, freshInstall = false))
    }

    @Test
    fun neverOnAFreshInstallOrAnOlderBuild() {
        assertFalse(WhatsNew.shouldShow(r, seenBuild = null, freshInstall = true))
        assertFalse(WhatsNew.shouldShow(r - 1, seenBuild = null, freshInstall = false))
    }

    @Test
    fun threeThingsEachWithATitleAndALine() {
        assertEquals(3, WhatsNew.ITEMS.size)
        WhatsNew.ITEMS.forEach { assertTrue(it.title.isNotBlank() && it.line.isNotBlank()) }
    }
}
