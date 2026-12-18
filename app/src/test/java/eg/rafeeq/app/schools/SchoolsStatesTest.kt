package parity.schools

import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.ui.AppendPhase
import eg.rafeeq.app.schools.ui.CardPhase
import eg.rafeeq.app.schools.ui.DirectoryPhase
import eg.rafeeq.app.schools.ui.Filters
import eg.rafeeq.app.schools.ui.NearestPhase
import eg.rafeeq.app.schools.ui.SchoolsCopy
import eg.rafeeq.app.schools.ui.SchoolsFlows
import eg.rafeeq.app.schools.ui.SchoolsStates
import eg.rafeeq.app.schools.ui.SchoolsUi
import eg.rafeeq.app.schools.ui.SourcePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The nineteen states of docs/benchmark-spec.md must each be reachable from the state model. */
class SchoolsStatesTest {

    private val row = SchoolsLogic.School(
        id = "s1", name = "مدرسة", type = "لغات / خاص", area = "القاهرة · مدينة نصر",
        address = "شارع", fees = "١٠٠", phone = "٠١٢٣", gov = "القاهرة", stages = listOf("الابتدائي")
    )

    @Test
    fun everySpecStateIsReachable() {
        val phases = (1..19).map { index ->
            val (state, section) = SchoolsStates.of(index)
            when {
                section.name == "WIZARD" -> "wizard"
                state.phase == DirectoryPhase.NO_RESULTS -> "no-results"
                state.phase == DirectoryPhase.SOURCE_EMPTY -> "source-empty"
                state.phase == DirectoryPhase.SOURCE_FAILED -> "source-failed"
                state.phase == DirectoryPhase.OFFLINE_NO_CACHE -> "offline-no-cache"
                state.phase == DirectoryPhase.LOADING -> "loading"
                state.append == AppendPhase.LOADING -> "appending"
                state.append == AppendPhase.FAILED -> "append-failed"
                state.card == CardPhase.BUSY -> "card-busy"
                state.card == CardPhase.FAILED -> "card-failed"
                state.card == CardPhase.LOADED -> "card-loaded"
                state.nearest == NearestPhase.DENIED -> "nearest-denied"
                state.nearest == NearestPhase.BUSY -> "nearest-busy"
                state.nearest == NearestPhase.RESULT -> "nearest-result"
                state.cached -> "offline-cache"
                state.filters.any -> "filtered"
                state.hasMore -> "paging-more"
                state.visible > SchoolsLogic.PAGE_SIZE -> "paging-end"
                else -> "ready"
            }
        }
        val expected = listOf(
            "loading", "ready", "filtered", "no-results", "source-empty", "source-failed",
            "appending", "append-failed", "paging-more", "paging-end", "offline-cache",
            "offline-no-cache", "card-busy", "card-failed", "card-loaded", "wizard",
            "nearest-denied", "nearest-busy", "nearest-result"
        )
        assertEquals(expected.size, phases.size)
        assertEquals(expected, phases)
    }

    @Test
    fun noResultsAndSourceEmptyAreDifferentStates() {
        val loaded = SchoolsUi().loaded(listOf(row), "2026-12-05")
        assertEquals(DirectoryPhase.NO_RESULTS, loaded.withFilters(Filters(query = "zzz")).phase)
        assertEquals(DirectoryPhase.SOURCE_EMPTY, SchoolsUi().loaded(emptyList(), "2026-12-05").phase)
    }

    @Test
    fun filterChangeResetsPagingAndKeepsSearchText() {
        val state = SchoolsUi().loaded(List(60) { row.copy(id = "s$it") }, "2026-12-05").nextPage().nextPage()
        assertEquals(75, state.visible)
        val filtered = state.withFilters(state.filters.copy(region = "الجيزة"))
        assertEquals(SchoolsLogic.PAGE_SIZE, filtered.visible)
        assertEquals(state.filters.query, filtered.filters.query)
    }

    @Test
    fun failedAppendKeepsLoadedRows() {
        val state = SchoolsUi().loaded(listOf(row), "2026-12-05").copy(append = AppendPhase.LOADING)
        val failed = state.appendFailed()
        assertEquals(1, failed.rows.size)
        assertEquals(AppendPhase.FAILED, failed.append)
    }

    @Test
    fun headingCountIsTheFilteredSetNotTheLoadedSet() {
        val rows = List(30) { index ->
            if (index < 10) row.copy(id = "s$index", area = "القاهرة · مدينة نصر", gov = "القاهرة")
            else row.copy(id = "s$index", area = "الجيزة · الدقي", gov = "الجيزة")
        }
        val state = SchoolsUi().loaded(rows, "2026-12-05").withFilters(Filters(region = "القاهرة"))
        assertEquals(10, state.headingCount)
        assertEquals(10, state.filtered.size)
        assertEquals(30, state.rows.size)
    }

    @Test
    fun cardFailureLeavesTheListAlone() {
        val rows = List(3) { row.copy(id = "s$it") }
        val state = SchoolsUi().loaded(rows, "2026-12-05").cardBusy("s1").cardFailed()
        assertEquals(3, state.rows.size)
        assertEquals(CardPhase.FAILED, state.card)
    }

    @Test
    fun offlineWithCacheKeepsRowsAndStamp() {
        val state = SchoolsUi().loaded(listOf(row), "2026-12-05").fromCache(listOf(row), "2026-12-05")
        assertTrue(state.cached)
        assertEquals(DirectoryPhase.READY, state.phase)
        assertEquals(SchoolsCopy.syncStamp("2026-12-05"), SchoolsCopy.syncStamp(state.syncedAt!!))
    }

    @Test
    fun offlineWithoutCacheIsNotBlank() {
        val state = SchoolsUi().copy(source = SourcePhase.FAILED, offline = true)
        assertEquals(DirectoryPhase.OFFLINE_NO_CACHE, state.phase)
    }

    @Test
    fun wizardChecklistTogglesBothWays() {
        // Item 19: no default flow — the case comes first, so pick one before touching its docs.
        val wizard = SchoolsUi().wizard.copy(flowId = SchoolsFlows.all.first().id)
        val flow = wizard.flow ?: error("expected a flow")
        val doc = flow.docs.first()
        val on = wizard.toggle(flow.id, 0, doc.label)
        assertTrue(on.isChecked(flow.id, 0, doc.label))
        val off = on.toggle(flow.id, 0, doc.label)
        assertTrue(!off.isChecked(flow.id, 0, doc.label))
    }
}

