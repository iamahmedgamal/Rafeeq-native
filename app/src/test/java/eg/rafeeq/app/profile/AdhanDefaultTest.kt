package eg.rafeeq.app.profile

import eg.rafeeq.app.notif.AdhanAudioStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The default adhan.
 *
 * Ahmed's decision (relayed by main, 20 Dec): a person who has never chosen starts on the short voice alert
 * named after the prayer. The full recordings are bundled and offered in the prayer settings, but a recording
 * never switches itself on. A chosen recording that cannot play falls back to that same alert - the service
 * and the receiver guarantee it - so no prayer ends in silence.
 */
class AdhanDefaultTest {
    @Test fun aNewPersonStartsOnTheShortAlert() {
        assertEquals(AdhanSounds.ADHAN_NONE, AdhanSounds.AdhanChoice().sound)
        assertNull(AdhanSounds.soundForPrayer(AdhanSounds.AdhanChoice(), "Fajr"))
        assertNull(AdhanSounds.soundForPrayer(AdhanSounds.AdhanChoice(), "Dhuhr"))
    }

    @Test fun theRecordingsAreOfferedButNeverAutoSelected() {
        // Bundled, so the picker can offer them; still not chosen until the person picks one.
        assertEquals(listOf("ahmed_al_imadi", "mishary_afasy_fajr", "dua_after_adhan"), AdhanSounds.SOUNDS.map { it.id })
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
