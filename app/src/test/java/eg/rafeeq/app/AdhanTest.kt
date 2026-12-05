package eg.rafeeq.app

import eg.rafeeq.app.worship.Adhan
import eg.rafeeq.app.worship.AdhanCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The adhan choice and its cache, without Android: three states, and the one that matters is a failed fetch. */
class AdhanTest {

    @get:Rule val tmp = TemporaryFolder()

    private val rec = Adhan.RECORDING

    @Test fun chimeIsTheDefaultAndIsNotARecording() {
        assertEquals("تنبيه قصير", Adhan.label(Adhan.CHIME_ONLY))
        assertEquals("تنبيه قصير", Adhan.label(null))
        assertEquals("تنبيه قصير", Adhan.label("something-removed-in-a-later-build"))
        assertFalse(Adhan.isRecording(Adhan.CHIME_ONLY))
        assertTrue(Adhan.isRecording(rec.id))
    }

    @Test fun theRecordingCarriesItsSourceAndLicence() {
        assertTrue(rec.url.startsWith("https://upload.wikimedia.org/"))
        assertEquals("CC0 1.0, modified", rec.licence)
        assertTrue(rec.licenceUrl.startsWith("https://commons.wikimedia.org/wiki/File:"))
        assertEquals("adhan-adhan-cc0-1.ogg", rec.cacheName)
    }

    @Test fun theChimeHasNoUrlSoNothingIsFetched() {
        assertTrue(Adhan.urlsFor(Adhan.CHIME_ONLY, null).isEmpty())
        assertTrue(Adhan.urlsFor(null, "/x.ogg").isEmpty())
    }

    @Test fun aCachedFilePlaysBeforeTheNetwork() {
        assertEquals(listOf("file:///tmp/a.ogg", rec.url), Adhan.urlsFor(rec.id, "/tmp/a.ogg"))
        assertEquals(listOf(rec.url), Adhan.urlsFor(rec.id, null))
    }

    @Test fun aFetchThatFailsLeavesNothingBehind() {
        val dir = tmp.newFolder("adhan")
        val out = AdhanCache.ensure(dir, rec) { _, target -> target.writeText("half"); false }
        assertNull(out)
        assertFalse(AdhanCache.cached(dir, rec))
        assertEquals(0, dir.listFiles()!!.size)
    }

    @Test fun aFetchThatWritesNothingIsNotACache() {
        val dir = tmp.newFolder("adhan2")
        assertNull(AdhanCache.ensure(dir, rec) { _, _ -> true })
        assertFalse(AdhanCache.cached(dir, rec))
    }

    @Test fun aGoodFetchLandsAtItsFinalNameAndIsReused() {
        val dir = tmp.newFolder("adhan3")
        var calls = 0
        val first = AdhanCache.ensure(dir, rec) { _, target -> calls++; target.writeText("ogg"); true }
        assertNotNull(first)
        assertEquals(AdhanCache.file(dir, rec).absolutePath, first!!.absolutePath)
        assertTrue(AdhanCache.cached(dir, rec))
        val second = AdhanCache.ensure(dir, rec) { _, target -> calls++; target.writeText("ogg"); true }
        assertEquals(first.absolutePath, second!!.absolutePath)
        assertEquals("the cached file is not fetched twice", 1, calls)
        assertEquals(1, File(dir, "").listFiles()!!.size)
    }
}
