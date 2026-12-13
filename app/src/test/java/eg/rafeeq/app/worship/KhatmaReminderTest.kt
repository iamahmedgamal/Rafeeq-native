package eg.rafeeq.app.worship

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The khatma reminder's "today or tomorrow" rule (Worship.jsx:1318-1322). */
class KhatmaReminderTest {
    private val cairo = ZoneId.of("Africa/Cairo")

    @Test fun aTimeLaterTodayFiresToday() {
        val now = Instant.parse("2026-12-05T15:00:00Z") // 17:00 Cairo
        val at = KhatmaReminder.nextOccurrence("20:30", now, cairo)!!
        assertEquals(Instant.parse("2026-12-05T18:30:00Z"), at)
    }

    @Test fun aTimeAlreadyPassedFiresTomorrow() {
        val now = Instant.parse("2026-12-05T15:00:00Z") // 17:00 Cairo
        val at = KhatmaReminder.nextOccurrence("08:15", now, cairo)!!
        assertEquals(Instant.parse("2026-12-06T06:15:00Z"), at)
    }

    @Test fun exactlyNowCountsAsPassed() {
        val now = Instant.parse("2026-12-05T18:30:00Z") // 20:30 Cairo
        assertEquals(Instant.parse("2026-12-06T18:30:00Z"), KhatmaReminder.nextOccurrence("20:30", now, cairo))
    }

    @Test fun badInputIsNoReminder() {
        assertNull(KhatmaReminder.nextOccurrence("", Instant.now(), cairo))
        assertNull(KhatmaReminder.nextOccurrence("25:00", Instant.now(), cairo))
        assertNull(KhatmaReminder.nextOccurrence("8:5", Instant.now(), cairo))
        assertNull(KhatmaReminder.parse(null))
        assertEquals(java.time.LocalTime.of(7, 5), KhatmaReminder.parse("07:05"))
    }
}
