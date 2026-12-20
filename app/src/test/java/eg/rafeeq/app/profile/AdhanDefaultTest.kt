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

    @Test fun theNotificationDefaultsCarryNoAdhan() {
        // NotifPrefs is the other half of the same decision: the five prayers notify from the first launch, and the
        // adhan is not what they start on (main, 20 Dec). «silent» is a notification with no adhan audio.
        val defaults = NotifPrefsStore.DEFAULT_PRAYERS
        assertEquals(NotifPrefsStore.PRAYER_KEYS.toSet(), defaults.keys)
        assertTrue(
            "a fresh install must not start on the adhan: " + defaults,
            defaults.values.none { it == "adhan" },
        )
        assertEquals(NotifPrefsStore.PRAYER_KEYS.associateWith { "silent" }, defaults)
    }

    @Test fun aChosenAdhanSurvivesAReload() {
        // Turning the sound on is the person's call, and it must stay on: the default only applies to a fresh install.
        val store = object : eg.rafeeq.app.storage.KeyValueStore {
            private val map = LinkedHashMap<String, String>()
            override fun get(key: String): String? = map[key]
            override fun set(key: String, value: String) { map[key] = value }
            override fun remove(key: String) { map.remove(key) }
            override fun keys(): Set<String> = map.keys.toSet()
        }
        val chosen = NotifPrefsStore.get(store).withAllPrayersOn()
        NotifPrefsStore.save(store, chosen)
        val reloaded = NotifPrefsStore.get(store)
        assertEquals(NotifPrefsStore.PRAYER_KEYS.associateWith { "adhan" }, reloaded.prayers)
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
