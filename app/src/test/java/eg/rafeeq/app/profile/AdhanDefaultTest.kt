package eg.rafeeq.app.profile

import eg.rafeeq.app.notif.AdhanAudioStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ahmed's rule: a recorded adhan is opt-in; the default alert never changes by itself. */
class AdhanDefaultTest {
    @Test fun defaultChoiceIsNoRecording() {
        assertEquals(AdhanSounds.ADHAN_NONE, AdhanSounds.AdhanChoice().sound)
        assertNull(AdhanSounds.soundForPrayer(AdhanSounds.AdhanChoice(), "Fajr"))
    }

    @Test fun catalogueIsTheThreeRecordingsWithDownloadUrls() {
        assertEquals(
            listOf("ahmed_al_imadi", "mishary_afasy_fajr", "dua_after_adhan"),
            AdhanSounds.SOUNDS.map { it.id },
        )
        AdhanSounds.SOUNDS.forEach { sound ->
            assertTrue(AdhanAudioStore.urlFor(sound.rawName).endsWith("/audio/adhan/${sound.file}"))
        }
    }

    @Test fun afasyIsFajrOnlyAndDuaNeverSoundsAsAdhan() {
        val afasy = AdhanSounds.soundById("mishary_afasy_fajr")!!
        assertTrue(AdhanSounds.appliesTo(afasy, "Fajr"))
        assertTrue(!AdhanSounds.appliesTo(afasy, "Dhuhr"))
        val dua = AdhanSounds.soundById("dua_after_adhan")!!
        assertTrue(!AdhanSounds.appliesTo(dua, "Fajr"))
    }
}
