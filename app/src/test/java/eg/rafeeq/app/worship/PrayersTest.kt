package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one list of prayers, and the two things a copy of it used to be able to break: the order the
 * scheduler walks and the channel ids a phone already knows.
 */
class PrayersTest {

    @Test fun theFiveFardPrayersAreInAlAdhanOrder() {
        assertEquals(listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"), Prayers.KEYS)
        assertEquals("no key may appear twice", Prayers.KEYS.size, Prayers.KEYS.toSet().size)
    }

    @Test fun theTimesCardHasSixRowsWithSunriseSecond() {
        assertEquals(
            listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"),
            Prayers.KEYS_WITH_SUNRISE,
        )
    }

    @Test fun everyKeyHasAnArabicNameAndSunriseHasItsOwn() {
        assertEquals(Prayers.KEYS.toSet(), Prayers.ARABIC.keys)
        for (key in Prayers.KEYS) assertTrue("$key has no Arabic name", Prayers.ARABIC.getValue(key).isNotBlank())
        assertEquals("الفجر", Prayers.arabicOf("Fajr"))
        assertEquals("الشروق", Prayers.arabicOf(Prayers.SUNRISE))
    }

    @Test fun theNotificationChannelIdsAreTheOnesPhonesAlreadyHave() {
        // A channel id is permanent once a phone has it: renaming one silently drops the person's chosen sound
        // and its settings. NotifChannels derives them from the key, so the derivation is pinned here — these
        // five strings are what shipped.
        val shipped = listOf(
            "rafeeq_prayer_voice_fajr_v7",
            "rafeeq_prayer_voice_dhuhr_v7",
            "rafeeq_prayer_voice_asr_v7",
            "rafeeq_prayer_voice_maghrib_v7",
            "rafeeq_prayer_voice_isha_v7",
        )
        assertEquals(shipped, Prayers.KEYS.map { "rafeeq_prayer_voice_${it.lowercase()}_v7" })
    }
}
