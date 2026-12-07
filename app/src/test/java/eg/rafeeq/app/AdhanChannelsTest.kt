package eg.rafeeq.app

import eg.rafeeq.app.notif.NotifChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The channel ids decide whether an install that already has the app ever hears the adhan, because a channel's sound
 * cannot be changed once it exists. That makes them worth a test rather than a comment.
 */
class AdhanChannelsTest {

    @Test fun everyPrayerHasItsOwnNewChannelId() {
        val ids = NotifChannels.PRAYERS.map { it.third }
        assertEquals(5, ids.toSet().size)
        assertTrue(ids.all { it.endsWith("_v7") })
        assertFalse(ids.any { it.endsWith("_v6") })
    }

    @Test fun anAlarmScheduledByThePreviousBuildLandsOnTheChannelWithTheAdhan() {
        assertEquals("rafeeq_prayer_voice_maghrib_v7", NotifChannels.resolve("rafeeq_prayer_voice_maghrib_v6"))
        assertEquals("rafeeq_prayer_voice_fajr_v7_novib", NotifChannels.resolve("rafeeq_prayer_voice_fajr_v6_novib"))
    }

    @Test fun theCurrentIdsAreLeftAlone() {
        NotifChannels.PRAYERS.forEach { assertEquals(it.third, NotifChannels.resolve(it.third)) }
        assertEquals(NotifChannels.SILENT_CHANNEL, NotifChannels.resolve(NotifChannels.SILENT_CHANNEL))
        assertEquals("rafeeq_adhan_silent_v3_novib", NotifChannels.resolve("rafeeq_adhan_silent_v3_novib"))
        assertEquals("something_else", NotifChannels.resolve("something_else"))
    }

    @Test fun theChannelAnAlarmNamesIsTheOneEnsureCreates() {
        NotifChannels.PRAYERS.forEach { meta ->
            assertEquals(meta.third, NotifChannels.adhanChannelId(meta.first, false, true))
            assertEquals(meta.third + "_novib", NotifChannels.adhanChannelId(meta.first, false, false))
            assertEquals(NotifChannels.SILENT_CHANNEL, NotifChannels.adhanChannelId(meta.first, true, true))
        }
    }
}
