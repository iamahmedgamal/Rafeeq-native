package eg.rafeeq.app.sync

import org.junit.Assert.*
import org.junit.Test

class SyncHealthSummaryTest {
    @Test fun classifiesStatesCorrectly() {
        val ok = SyncStatus()
        assertEquals(SyncHealthSummary.State.NEVER_SYNCED, SyncHealthSummary.build(ok, null, 0).state)
        assertEquals(SyncHealthSummary.State.HEALTHY, SyncHealthSummary.build(ok, 1_700_000_000_000L, 0).state)
        assertEquals(SyncHealthSummary.State.PENDING_CHANGES, SyncHealthSummary.build(ok, 1_700_000_000_000L, 2).state)
        val warn = SyncStatus(tooLargeDocs = listOf("expenses"))
        assertEquals(SyncHealthSummary.State.ATTENTION_NEEDED, SyncHealthSummary.build(warn, 1_700_000_000_000L, 0).state)
    }

    @Test fun formatsRelativeSyncAges() {
        val now = 10_000_000_000L
        assertEquals("لم تتم مزامنة بعد" to null, SyncHealthSummary.lastSyncAge(null, now))
        assertEquals("منذ لحظات" to null, SyncHealthSummary.lastSyncAge(now - 20_000L, now))
        assertEquals("منذ {n} دقيقة" to 5, SyncHealthSummary.lastSyncAge(now - 5 * 60_000L, now))
        assertEquals("منذ {n} ساعة" to 3, SyncHealthSummary.lastSyncAge(now - 3 * 3_600_000L, now))
        assertEquals("منذ {n} يوم" to 2, SyncHealthSummary.lastSyncAge(now - 2 * 86_400_000L, now))
    }
}
