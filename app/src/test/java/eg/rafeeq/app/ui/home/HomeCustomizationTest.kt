package eg.rafeeq.app.ui.home

import eg.rafeeq.app.storage.HomeLayout
import eg.rafeeq.app.storage.HomeLayoutStore
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.sync.SyncDocs
import eg.rafeeq.app.sync.SyncOwner
import eg.rafeeq.app.sync.SyncPayloads
import eg.rafeeq.app.sync.SyncingKeyValueStore
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class HomeCustomizationTest {
    @Test fun emergencyStaysVisibleAndPinRestoresHiddenTile() {
        val initial = HomeLayout()
        assertEquals(initial, initial.toggleHidden("emergency"))
        val hidden = initial.togglePin("products").toggleHidden("products")
        assertFalse("products" in hidden.pinned)
        assertEquals(listOf("goals", "emergency"), hidden.arrange(listOf("goals", "products", "emergency")) { it })
        val pinned = hidden.togglePin("products")
        assertEquals(listOf("products", "goals", "emergency"), pinned.arrange(listOf("goals", "products", "emergency")) { it })
    }

    @Test fun rowSpansNeverReorderOrDuplicateCards() {
        val ids = listOf("services", "goals", "emergency", "schools", "worship", "transit")
        for (columns in 1..3) for (mask in 0..63) {
            val layout = HomeLayout(wide = ids.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet())
            val rows = layout.rows(ids, columns) { it }
            assertEquals(ids, rows.flatten())
            assertTrue(rows.all { row -> row.size in 1..columns && (row.none { it in layout.wide } || row.size == 1) })
        }
    }

    @Test fun settingsSyncRestoresLayoutAndExplicitReset() {
        val first = MemoryStore()
        val second = MemoryStore()
        val custom = HomeLayout().toggleHidden("expenses").togglePin("transit").toggleWidth("transit")
        assertEquals(SyncDocs.SETTINGS, SyncPayloads.docIdForKey(HomeLayoutStore.KEY))
        assertEquals(SyncDocs.SETTINGS, SyncPayloads.docIdForKey("rfq_planner_v1"))
        for (layout in listOf(custom, HomeLayout())) {
            HomeLayoutStore.save(first, layout)
            val before = HomeLayoutStore.revision.value
            val payload = SyncPayloads.build(SyncDocs.SETTINGS, first, null)!!
            assertTrue(SyncPayloads.apply(SyncDocs.SETTINGS, payload, second, null))
            assertEquals(layout, HomeLayoutStore.read(second))
            assertTrue(HomeLayoutStore.revision.value > before)
        }
    }

    @Test fun switchingOwnersClearsCustomizationWithoutAnUpload() {
        val store = SyncingKeyValueStore(MemoryStore())
        SyncOwner.bind(store, "one")
        HomeLayoutStore.save(store, HomeLayout().toggleHidden("community"))
        store.set("rfq_planner_v1", "{}")
        var writes = 0
        store.onDirty = { _, _, _ -> writes++ }
        SyncOwner.bind(store, "two")
        assertNull(store.get(HomeLayoutStore.KEY))
        assertNull(store.get("rfq_planner_v1"))
        assertEquals(0, writes)
    }

    @Test fun malformedOrFutureSettingsDoNotGetSilentlyOverwritten() {
        assertNull(HomeLayoutStore.decode("broken"))
        assertNull(HomeLayoutStore.decode("""{"v":2,"pin":[],"hide":[],"wide":[]}"""))
        assertNull(HomeLayoutStore.decode("""{"v":1,"pin":["../"],"hide":[],"wide":[]}"""))
        val guarded = HomeLayoutStore.decode("""{"v":1,"pin":[],"hide":["emergency"],"wide":[]}""")
        assertTrue(guarded!!.visible("emergency"))
    }

    @Test fun tripAndReminderUseFutureScheduleOnly() {
        val now = Instant.parse("2026-12-28T10:30:00Z")
        val next = now.plusSeconds(3600).toEpochMilli()
        val trip = HomeBrief.trip("""[{"name":"old","atMillis":1},{"name":"Rail","type":"train","atMillis":$next}]""", now, true)
        assertEquals("transit:trains", trip?.target)
        assertEquals("Rail · in 1h 0m", trip?.label)
        assertNull(HomeBrief.trip("""[{"name":"no time"}]""", now, false))
        assertNull(HomeBrief.reminders("""{"id-card":{"at":10}}""", now, false))
        assertEquals("service:passport", HomeBrief.reminders("""{"passport":{"at":$next}}""", now, true)?.target)
        assertNull(HomeBrief.reminders("""{"../invalid":{"at":$next}}""", now, true))
    }

    @Test fun budgetObeysThresholdAndPrivacy() {
        assertNull(HomeBrief.budgetPercent(79.99, 100.0))
        assertEquals(80, HomeBrief.budgetPercent(80.0, 100.0))
        assertNull(HomeBrief.budgetPercent(Double.NaN, 100.0))
        assertNull(HomeBrief.budgetPercent(85.0, 0.0))
        val store = MemoryStore(mapOf("rfq_monthly_budget_limit" to "100"))
        val now = Instant.parse("2026-12-28T10:30:00Z")
        assertEquals("expenses", HomeBrief.local(store, now, true, 85.0, HomeLayout(), emptySet()).single().target)
        assertTrue(HomeBrief.local(store, now, true, 85.0, HomeLayout().toggleHidden("expenses"), emptySet()).isEmpty())
        assertTrue(HomeBrief.local(store, now, true, 85.0, HomeLayout(), setOf("expenses")).isEmpty())
    }

    @Test fun sectionShortcutsUseTheSameRoutesInBothLanguages() {
        for (id in listOf("transit", "services", "products", "worship", "vault", "expenses")) {
            val ar = shortcuts(id, false)
            val en = shortcuts(id, true)
            assertTrue(ar.isNotEmpty())
            assertEquals(ar.map { it.target }, en.map { it.target })
            assertTrue(ar.zip(en).all { (a,b) -> a.label != b.label })
        }
        assertTrue(shortcuts("unknown", false).isEmpty())
    }
}
