package eg.rafeeq.app.worship

import org.junit.Assert.*
import org.junit.Test

class ListenSleepTimerTest {
    @Test fun presetsAndFormatting() {
        assertEquals(listOf(15, 30, 60), ListenSleepTimer.PRESETS_MINUTES)
        val end = ListenSleepTimer.endTimeMs(1_000L, 15)
        assertEquals(901_000L, end)
        assertEquals(900L, ListenSleepTimer.remainingSeconds(end, 1_000L))
        assertEquals("15:00", ListenSleepTimer.format(900L))
        assertEquals("00:05", ListenSleepTimer.format(5L))
        assertFalse(ListenSleepTimer.isExpired(end, 900_999L))
        assertTrue(ListenSleepTimer.isExpired(end, 901_000L))
        assertEquals(0L, ListenSleepTimer.remainingSeconds(end, 999_000L))
    }
}
