package eg.rafeeq.app.mushaf

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Offline storage of one surah: what a download leaves on disk, what a delete
 * takes away, and what is refused.
 */
class SurahAudioStoreTest {

    private val root: File = Files.createTempDirectory("mushaf-audio-test").toFile()

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    private fun store() = SurahAudioStore(root)

    private fun audioBytes(size: Int = 32 * 1024): ByteArray = ByteArray(size) { 0x41 }

    private fun httpWith(bytes: ByteArray, status: Int = 200) =
        Mp3QuranTestSupport.FakeHttp(bytes, status = status, contentType = "audio/mpeg")

    @Test fun aSurahIsMissingUntilItIsDownloaded() {
        val store = store()
        assertTrue(store.state("mahmoud-husary/r1", 1) is SurahAudioStore.State.Missing)
        assertFalse(store.isDownloaded("mahmoud-husary/r1", 1))
    }

    @Test fun aDownloadStoresAudioAndTimingsTogether() {
        val store = store()
        val timings = Mp3QuranTestSupport.fixture("ayah-timings-1.json")
        val result = store.download(
            recitationCode = "mahmoud-husary/r1",
            surah = 1,
            audioUrl = "https://server13.mp3quran.net/husr/001.mp3",
            timingsJson = timings,
            http = httpWith(audioBytes())
        )

        assertTrue(result is SurahAudioStore.SaveResult.Saved)
        assertEquals(32 * 1024L, (result as SurahAudioStore.SaveResult.Saved).bytes)
        assertTrue(store.isDownloaded("mahmoud-husary/r1", 1))
        val state = store.state("mahmoud-husary/r1", 1) as SurahAudioStore.State.Ready
        assertTrue(state.hasTimings)
        assertEquals(timings, store.storedTimings("mahmoud-husary/r1", 1))
        assertEquals(listOf(1), store.downloadedSurahs("mahmoud-husary/r1"))
        assertTrue(store.storedBytes() >= 32 * 1024L)
        // The recitation code's slash became one folder name.
        assertTrue(File(root, "mahmoud-husary-r1/001.mp3").isFile)
        assertTrue(File(root, "mahmoud-husary-r1/001.json").isFile)
    }

    @Test fun aTinyFileIsRefusedAndLeavesNothingBehind() {
        val store = store()
        val result = store.download(
            recitationCode = "mahmoud-husary/r1",
            surah = 1,
            audioUrl = "https://server13.mp3quran.net/husr/001.mp3",
            timingsJson = Mp3QuranTestSupport.fixture("ayah-timings-1.json"),
            http = httpWith(ByteArray(120))
        )

        assertTrue(result is SurahAudioStore.SaveResult.Failed)
        assertFalse(store.isDownloaded("mahmoud-husary/r1", 1))
        assertNull(store.storedTimings("mahmoud-husary/r1", 1))
    }

    @Test fun aFailedResponseStoresNoAudio() {
        val store = store()
        val result = store.download(
            recitationCode = "mahmoud-husary/r1",
            surah = 1,
            audioUrl = "https://server13.mp3quran.net/husr/001.mp3",
            timingsJson = Mp3QuranTestSupport.fixture("ayah-timings-1.json"),
            http = httpWith(audioBytes(), status = 404)
        )

        assertTrue(result is SurahAudioStore.SaveResult.Failed)
        assertFalse(store.isDownloaded("mahmoud-husary/r1", 1))
    }

    @Test fun aSurahWithNoTimingsIsNotDownloaded() {
        val store = store()
        val result = store.download(
            recitationCode = "mahmoud-husary/r1",
            surah = 1,
            audioUrl = "https://server13.mp3quran.net/husr/001.mp3",
            timingsJson = "",
            http = httpWith(audioBytes())
        )

        assertTrue(result is SurahAudioStore.SaveResult.Failed)
        assertFalse(store.isDownloaded("mahmoud-husary/r1", 1))
    }

    @Test fun deleteGivesTheSpaceBack() {
        val store = store()
        store.download(
            recitationCode = "mahmoud-husary/r1",
            surah = 1,
            audioUrl = "https://server13.mp3quran.net/husr/001.mp3",
            timingsJson = Mp3QuranTestSupport.fixture("ayah-timings-1.json"),
            http = httpWith(audioBytes())
        )
        assertTrue(store.delete("mahmoud-husary/r1", 1))

        assertFalse(store.isDownloaded("mahmoud-husary/r1", 1))
        assertNull(store.storedTimings("mahmoud-husary/r1", 1))
        assertTrue(store.downloadedSurahs("mahmoud-husary/r1").isEmpty())
        assertFalse(File(root, "mahmoud-husary-r1").exists())
        assertEquals(0L, store.storedBytes())
    }

    @Test fun surahFilesAreNamedWithThreeDigits() {
        val store = store()
        assertEquals("002.mp3", store.audioFile("mahmoud-husary/r1", 2).name)
        assertEquals("114.json", store.timingsFile("mahmoud-husary/r1", 114).name)
        assertEquals("mahmoud-husary-r1", SurahAudioStore.folderName("mahmoud-husary/r1"))
    }

    @Test fun cancellingLeavesNothingAndIsNotCountedAsDownloaded() {
        val store = store()
        val result = store.download(
            recitationCode = "mahmoud-husary/r1",
            surah = 2,
            audioUrl = "https://server13.mp3quran.net/husr/002.mp3",
            timingsJson = Mp3QuranTestSupport.fixture("ayah-timings-2.json"),
            http = httpWith(audioBytes()),
            shouldContinue = { false }
        )

        assertEquals(SurahAudioStore.SaveResult.Cancelled, result)
        assertFalse(store.isDownloaded("mahmoud-husary/r1", 2))
        assertNull(store.storedTimings("mahmoud-husary/r1", 2))
        assertEquals(0L, store.storedBytes())
    }

    @Test fun aDownloadThatIsNotCancelledStillFinishes() {
        val store = store()
        val result = store.download(
            recitationCode = "mahmoud-husary/r1",
            surah = 2,
            audioUrl = "https://server13.mp3quran.net/husr/002.mp3",
            timingsJson = Mp3QuranTestSupport.fixture("ayah-timings-2.json"),
            http = httpWith(audioBytes()),
            shouldContinue = { true }
        )

        assertTrue(result is SurahAudioStore.SaveResult.Saved)
        assertTrue(store.isDownloaded("mahmoud-husary/r1", 2))
    }
}
