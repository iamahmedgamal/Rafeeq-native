package eg.rafeeq.app

import eg.rafeeq.app.core.AlwaysOnline
import eg.rafeeq.app.core.Connectivity
import eg.rafeeq.app.ui.kit.OfflineCopy
import eg.rafeeq.app.ui.kit.OfflineEssentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The offline banner's copy and its two lists, against utils/onlineStatus.js. */
class OfflineNoticeTest {

    @Test fun theBannerIsLegacysSentence() {
        assertEquals("مفيش نت دلوقتي. الأساسيات شغالة من المحفوظ على موبايلك.", OfflineCopy.banner)
        assertEquals("إيه اللي شغال أوفلاين؟", OfflineCopy.toggle)
        assertEquals("شغال دلوقتي", OfflineCopy.worksTitle)
        assertEquals("بيستنى رجوع النت", OfflineCopy.needsTitle)
    }

    @Test fun theListsAreLegacysAndNothingIsInBoth() {
        val works = OfflineEssentials.works.map { it.id }
        val net = OfflineEssentials.needsNet.map { it.id }
        assertEquals(listOf("prayer", "mushaf", "adhkar", "transit", "services", "products", "schools", "bills"), works)
        assertEquals(listOf("community", "ask", "rates", "refresh"), net)
        assertTrue("a section cannot both work and wait", works.intersect(net.toSet()).isEmpty())
    }

    @Test fun theOnDeviceChipNamesFamilyOnlyWhenTheBuildHasIt() {
        val full = OfflineEssentials.worksFor(healthFeatures = true).last()
        val play = OfflineEssentials.worksFor(healthFeatures = false).last()
        assertEquals("local", full.id)
        assertTrue(full.label.contains("بيتك وولادك"))
        assertFalse(play.label.contains("بيتك"))
        assertEquals(9, OfflineEssentials.worksFor(true).size)
    }

    @Test fun nothingInTheBannerPromisesAnAdhan() {
        val lines = listOf(OfflineCopy.banner, OfflineCopy.toggle, OfflineCopy.worksTitle, OfflineCopy.needsTitle) +
            OfflineEssentials.worksFor(true).map { it.label } + OfflineEssentials.needsNet.map { it.label }
        lines.forEach { assertFalse("adhan in: $it", it.contains("أذان")) }
    }

    @Test fun theDefaultConnectivitySaysOnline() {
        assertFalse(AlwaysOnline.isOffline())
        // and its listener is a no-op that can be disposed without doing anything
        val stop: () -> Unit = AlwaysOnline.observe { }
        stop()
    }

    private fun Connectivity.neverCalled() = Unit
}
