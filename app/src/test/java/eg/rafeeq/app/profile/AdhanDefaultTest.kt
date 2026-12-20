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

    @Test fun theNotificationDefaultIsTheAppsOwnPrayerVoice() {
        // NotifPrefs is the other half of the same decision (main, 20 Dec): the five prayers notify from the first
        // launch with the app's own voice announcement for that prayer — «adhan» is that mode; «silent» would be no
        // sound and the phone's default tone is the thing Ahmed called a disaster. The recording stays unchosen.
        val defaults = NotifPrefsStore.DEFAULT_PRAYERS
        assertEquals(NotifPrefsStore.PRAYER_KEYS.toSet(), defaults.keys)
        assertEquals(NotifPrefsStore.PRAYER_KEYS.associateWith { "adhan" }, defaults)
        // …and the five voice files the mode plays are bundled, by name.
        for (key in NotifPrefsStore.PRAYER_KEYS) {
            val raw = eg.rafeeq.app.notif.NotifChannels.rawNameForPrayer(key)
            val file = listOf("app/src/main/res/raw/", "src/main/res/raw/").map { java.io.File(it + raw + ".mp3") }
                .firstOrNull { it.isFile }
            assertTrue("the app's own prayer voice for $key is not bundled ($raw.mp3)", file != null)
        }
        // A fresh install chooses no recording.
        assertNull(AdhanSounds.soundForPrayer(AdhanSounds.AdhanChoice(), "Fajr"))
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
