package eg.rafeeq.app

import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.DailyNotifier
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.ServiceReminders
import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceRemindersTest {
    private class FakeNotifier(var ok: Boolean = true) : DailyNotifier {
        val scheduled = mutableMapOf<Int, String>()
        val scheduledAt = mutableMapOf<Int, Long>()
        val cancelled = mutableListOf<Int>()
        override fun scheduleDaily(id: Int, hour: Int, minute: Int, title: String, body: String): Boolean {
            if (ok) scheduled[id] = body
            return ok
        }
        override fun scheduleOnce(id: Int, atMillis: Long, title: String, body: String): Boolean {
            if (ok) { scheduled[id] = body; scheduledAt[id] = atMillis }
            return ok
        }
        override fun cancel(id: Int) {
            cancelled += id
            scheduled.remove(id)
            scheduledAt.remove(id)
        }
    }

    /** A fixed instant the tests arm against, in the future. */
    private fun at(hoursFromNow: Long = 24) = System.currentTimeMillis() + hoursFromNow * 3_600_000L

    private fun service(id: String) = GovernmentService(
        id = id, name = "خدمة $id", source = "", sourceTitle = "", sourceUrl = "",
        checkedAt = "", online = "", office = "", documents = emptyList(),
        steps = emptyList(), fees = emptyList(), note = "",
    )

    @Test
    fun collidingLegacySlotsGetDistinctAllocatedIds() {
        // Find two ids whose truncated hash collides in the old scheme.
        val bySlot = mutableMapOf<Int, String>()
        var a: String? = null
        var b: String? = null
        for (i in 0 until 100_000) {
            val id = "svc-$i"
            val slot = ServiceReminders.legacyId(id)
            val prev = bySlot.putIfAbsent(slot, id)
            if (prev != null) { a = prev; b = id; break }
        }
        val first = a!!; val second = b!!
        assertEquals(ServiceReminders.legacyId(first), ServiceReminders.legacyId(second))

        val notifier = FakeNotifier()
        val services = AppServices(store = MemoryStore(), notifier = notifier)
        assertTrue(ServiceReminders.arm(services, service(first), at()))
        assertTrue(ServiceReminders.arm(services, service(second), at(48)))
        // Both armed at once, on different ids: neither replaced the other.
        assertEquals(2, notifier.scheduled.size)
        assertTrue(ServiceReminders.isArmed(services, first))
        assertTrue(ServiceReminders.isArmed(services, second))

        // Cancelling one leaves the other armed.
        ServiceReminders.cancel(services, first)
        assertFalse(ServiceReminders.isArmed(services, first))
        assertTrue(ServiceReminders.isArmed(services, second))
        assertEquals(1, notifier.scheduled.size)
    }

    @Test
    fun allocationIsStableWhileArmedAndInBand() {
        val services = AppServices(store = MemoryStore(), notifier = FakeNotifier())
        val id1 = ServiceReminders.allocate(services, "national-id")
        val id2 = ServiceReminders.allocate(services, "national-id")
        assertEquals(id1, id2)
        assertTrue(id1 in ServiceReminders.BASE until ServiceReminders.BASE + ServiceReminders.SPAN)
    }

    @Test
    fun failedArmDoesNotClaimArmed() {
        val services = AppServices(store = MemoryStore(), notifier = FakeNotifier(ok = false))
        assertFalse(ServiceReminders.arm(services, service("passport"), at()))
        assertFalse(ServiceReminders.isArmed(services, "passport"))
    }

    @Test
    fun cancelWithoutRegistryStillCancelsLegacyId() {
        val notifier = FakeNotifier()
        val services = AppServices(store = MemoryStore(), notifier = notifier)
        ServiceReminders.cancel(services, "old-service")
        assertEquals(listOf(ServiceReminders.legacyId("old-service")), notifier.cancelled)
    }
}
