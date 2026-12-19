package eg.rafeeq.app.profile

import eg.rafeeq.app.notif.AdhanAudioStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The default adhan.
 *
 * SPEC CHANGED ON PURPOSE (main's decision, 19 Dec): a person who has never chosen starts on the full
 * recording - Ahmed Al-Imadi for the five prayers, Mishary Alafasy for Fajr - because the app now carries
 * those recordings in res/raw. The short voice alert is the fallback the service and the receiver post when
 * a recording cannot play, not the default. The earlier rule ("a recording is opt-in") was written when the
 * APK carried no recording at all; this replaces it.
 */
class AdhanDefaultTest {
    @Test fun aNewPersonStartsOnTheFullRecording() {
        assertEquals("ahmed_al_imadi", AdhanSounds.AdhanChoice().sound)
        assertEquals("mishary_afasy_fajr", AdhanSounds.soundForPrayer(AdhanSounds.AdhanChoice(), "Fajr")?.id)
        assertEquals("ahmed_al_imadi", AdhanSounds.soundForPrayer(AdhanSounds.AdhanChoice(), "Dhuhr")?.id)
    }

    @Test fun theStoredChoiceStillWins() {
        // Somebody who picked the short alert keeps it: the default only applies when nothing is stored.
        val chosen = AdhanSounds.sanitizeAdhanChoice(AdhanSounds.AdhanChoice(sound = AdhanSounds.ADHAN_NONE, perPrayer = emptyMap()))
        assertEquals(AdhanSounds.ADHAN_NONE, chosen.sound)
        assertNull(AdhanSounds.soundForPrayer(chosen, "Fajr"))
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
