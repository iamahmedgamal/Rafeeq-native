package eg.rafeeq.app

import eg.rafeeq.app.notif.AdviceScheduler
import eg.rafeeq.app.notif.SmartTemplates
import eg.rafeeq.app.profile.AdvicePolicy
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.profile.QuietHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class AdviceSchedulerTest {
    private val now = ZonedDateTime.of(2026, 12, 4, 9, 0, 0, 0, ZoneId.of("Africa/Cairo")) // Friday
    private fun prefs(smart: Map<String, String>, quiet: QuietHours = QuietHours(false, "23:00", "06:30"), tone: String = "tone1") =
        NotifPrefs(mapOf("Fajr" to "adhan"), "voice", "cairo_abdulbasit", tone, true, true, true, true, false, quiet, smart)
    private val policy = AdvicePolicy(true, 3, true, QuietHours(false, "23:00", "06:30"), emptyMap(), "")

    @Test fun offCategoriesAreNotScheduled() {
        val p = AdviceScheduler.plan(SmartTemplates.DEFAULT, prefs(mapOf("smartAdhkar" to "off", "smartFasting" to "off", "smartServices" to "off", "smartFamily" to "off", "smartGeneral" to "off")), policy, now)
        assertTrue(p.isEmpty())
    }

    @Test fun dailyAdhkarGoesToItsNextTimeToday() {
        val p = AdviceScheduler.plan(SmartTemplates.DEFAULT, prefs(mapOf("smartAdhkar" to "silent")), policy, now)
        // adhkar_morning 07:30 has passed at 09:00 so it goes to tomorrow; adhkar_evening 16:30 is today;
        // friday_kahf is a smartAdhkar template at 09:30 today; adhkar_sleep is disabled in the defaults.
        assertEquals(listOf("adhkar_morning", "adhkar_evening", "friday_kahf"), p.map { it.templateId })
        fun at(i: Int) = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(p[i].atMillis), now.zone)
        assertEquals(5, at(0).dayOfMonth); assertEquals(7, at(0).hour); assertEquals(30, at(0).minute)
        assertEquals(4, at(1).dayOfMonth); assertEquals(16, at(1).hour)
        assertEquals(DayOfWeek.FRIDAY, at(2).dayOfWeek); assertEquals(9, at(2).hour); assertEquals(30, at(2).minute)
        assertTrue(p.all { it.silent })
    }

    /** The fasting reminders are meant for the evening BEFORE the fast ("تذكير بصيام غدٍ الاثنين" / "غدٍ الخميس"). */
    @Test fun fastingRemindersLandTheEveningBefore() {
        val p = AdviceScheduler.plan(SmartTemplates.DEFAULT, prefs(mapOf("smartFasting" to "sound")), policy, now)
        val byId = p.associateBy { it.templateId }
        assertEquals(DayOfWeek.SUNDAY, ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(byId.getValue("fasting_mon").atMillis), now.zone).dayOfWeek)
        assertEquals(DayOfWeek.WEDNESDAY, ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(byId.getValue("fasting_thu").atMillis), now.zone).dayOfWeek)
        assertEquals(false, byId.getValue("fasting_mon").silent)
    }

    @Test fun quietHoursDropTemplates() {
        // 23:00-06:30 wraps midnight; 07:30 is outside it, so morning survives. A window covering the whole morning drops it.
        val morning = AdviceScheduler.plan(SmartTemplates.DEFAULT, prefs(mapOf("smartAdhkar" to "silent"), QuietHours(true, "23:00", "06:30")), policy, now)
        assertTrue(morning.any { it.templateId == "adhkar_evening" })
        val blocked = AdviceScheduler.plan(SmartTemplates.DEFAULT, prefs(mapOf("smartAdhkar" to "silent"), QuietHours(true, "00:00", "23:59")), policy, now)
        assertTrue(blocked.isEmpty())
    }

    @Test fun idsFollowPosition() {
        val p = AdviceScheduler.plan(SmartTemplates.DEFAULT, prefs(mapOf("smartAdhkar" to "sound", "smartFasting" to "sound")), policy.copy(maxPerDay = 5), now)
        assertEquals(p.indices.map { 9300 + it }, p.map { it.id })
    }
}
