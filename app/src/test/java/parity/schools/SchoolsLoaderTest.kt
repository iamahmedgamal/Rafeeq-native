package parity.schools

import eg.rafeeq.app.schools.FakeSchoolsSource
import eg.rafeeq.app.schools.SchoolsCache
import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.SchoolsLogic.School
import eg.rafeeq.app.schools.ui.AppendPhase
import eg.rafeeq.app.schools.ui.CardPhase
import eg.rafeeq.app.schools.ui.DirectoryPhase
import eg.rafeeq.app.schools.ui.Filters
import eg.rafeeq.app.schools.ui.SchoolsCopy
import eg.rafeeq.app.schools.ui.SchoolsLoader
import eg.rafeeq.app.schools.ui.SchoolsUi
import eg.rafeeq.app.schools.ui.SourcePhase
import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import parity.runSuspendForTest

/**
 * The six findings from the independent review of the Schools screen, each as a test that fails on the code as
 * it was delivered: paging, the card retry, offline behaviour, the type chips, the single-stage decode and the
 * empty sync. The loader exists so these paths are testable at all; before it they lived inside the composable.
 */
class SchoolsLoaderTest {

    private fun school(id: String, type: String = "إنترناشونال", stages: List<String> = listOf("الابتدائي")) =
        School(id = id, name = "مدرسة $id", type = type, area = "القاهرة · مدينة نصر", gov = "القاهرة", stages = stages)

    private fun rows(count: Int) = (0 until count).map { school("p$it") }

    private fun loader(source: FakeSchoolsSource, store: MemoryStore) = SchoolsLoader(source, store) { "2026-12-05" }

    // (c) offline
    @Test
    fun anOfflineBuildNeverCallsTheSource() {
        val source = FakeSchoolsSource(online = false)
        val store = MemoryStore()
        val ui = runSuspendForTest { loader(source, store).refresh(SchoolsUi()) }
        assertEquals("an offline build must not request the directory", 0, source.directoryCalls)
        assertTrue(ui.offline)
        assertEquals(DirectoryPhase.OFFLINE_NO_CACHE, ui.phase)

        val card = runSuspendForTest { loader(source, store).openCard(ui, "s1") }
        assertEquals("an offline build must not request a card", 0, source.cardCalls)
        assertEquals(CardPhase.FAILED, card.card)
    }

    @Test
    fun theOfflineRetryReadsTheCacheAndNeverTheNetwork() {
        val source = FakeSchoolsSource(rows(3))
        val store = MemoryStore()
        val first = runSuspendForTest { loader(source, store).refresh(SchoolsUi()) }
        assertEquals(1, source.directoryCalls)
        // Search and browse keep working from what was loaded, with no second call.
        val again = loader(source, store).retryFromCache(first)
        assertEquals("retry from cache must not touch the network", 1, source.directoryCalls)
        assertEquals(3, again.rows.size)
        assertTrue(again.cached)
        assertEquals(3, again.filtered.size)
    }

    // (f) empty sync
    @Test
    fun anEmptySyncClearsTheCacheItReplaced() {
        val store = MemoryStore()
        store.set(SchoolsLogic.CACHE_KEY, SchoolsCache.encode(SchoolsLogic.payload(rows(2), "2026-12-04")))
        val source = FakeSchoolsSource(emptyList())
        val ui = runSuspendForTest { loader(source, store).refresh(SchoolsUi()) }
        assertEquals(0, ui.rows.size)
        assertEquals(DirectoryPhase.SOURCE_EMPTY, ui.phase)
        val cached = SchoolsCache.decode(store.get(SchoolsLogic.CACHE_KEY))
        assertEquals("a successful sync with no rows has to clear the old cache", 0, cached.items.size)
    }

    // (a) paging
    @Test
    fun theNextPageAsksForTheRowAfterTheLastOne() {
        val source = FakeSchoolsSource(rows(30)).apply { pageSize = 25 }
        val store = MemoryStore()
        val first = runSuspendForTest { loader(source, store).refresh(SchoolsUi()) }
        assertEquals(25, first.rows.size)
        assertTrue(first.hasMore)
        val second = runSuspendForTest { loader(source, store).appendPage(first) }
        assertEquals(30, second.rows.size)
        assertEquals(AppendPhase.IDLE, second.append)
        assertEquals("the second request must carry the last loaded row", listOf(null, "p24"), source.cursors)
        assertEquals(30, second.rows.map { it.id }.distinct().size)
        assertEquals("a short page means the directory is exhausted", 30, second.shown.size)
        assertTrue(!second.hasMore)
    }

    @Test
    fun aFailedAppendKeepsTheRowsAlreadyOnScreen() {
        val source = FakeSchoolsSource(rows(30)).apply { pageSize = 25 }
        val store = MemoryStore()
        val first = runSuspendForTest { loader(source, store).refresh(SchoolsUi()) }
        source.directoryFailuresLeft = 1
        val after = runSuspendForTest { loader(source, store).appendPage(first) }
        assertEquals(AppendPhase.FAILED, after.append)
        assertEquals("a failed next page must not lose the 25 rows", 25, after.rows.size)
        assertEquals(25, after.shown.size)
    }

    @Test
    fun showingRowsAlreadyLoadedAsksTheSourceForNothing() {
        val source = FakeSchoolsSource(rows(30))
        val store = MemoryStore()
        val first = runSuspendForTest { loader(source, store).refresh(SchoolsUi()) }
        assertEquals(25, first.shown.size)
        assertTrue(first.hasMore)
        val second = runSuspendForTest { loader(source, store).appendPage(first) }
        assertEquals("rows already in hand must not cost a request", 1, source.directoryCalls)
        assertEquals(30, second.shown.size)
    }

    // (b) card retry
    @Test
    fun aCardRetryReasksOnlyThatRowAndLeavesTheList() {
        val source = FakeSchoolsSource(rows(3)).apply { cardFailuresLeft = 1 }
        val store = MemoryStore()
        val loaded = runSuspendForTest { loader(source, store).refresh(SchoolsUi()) }
        val failed = runSuspendForTest { loader(source, store).openCard(loaded, "p1") }
        assertEquals(CardPhase.FAILED, failed.card)
        assertEquals("p1", failed.cardId)
        assertEquals(3, failed.rows.size)
        val retried = runSuspendForTest { loader(source, store).openCard(failed, failed.cardId!!) }
        assertEquals(CardPhase.LOADED, retried.card)
        assertEquals("p1", retried.cardRow?.id)
        assertEquals(2, source.cardCalls)
        assertEquals("the list must not move when a card retries", 3, retried.rows.size)
    }

    // (d) type chips
    @Test
    fun aTypeChipKeyIsWhatTheFilterCompares() {
        // The chips show the display labels; the directory stores the canonical values, and all three differ.
        val chips = SchoolsLogic.typeChips(SchoolsCopy.TYPES)
        assertEquals(3, chips.size)
        chips.forEach { (key, label) ->
            assertTrue("the chip key for $label has to differ from its label", key != label)
        }
        val data = chips.mapIndexed { index, (key, _) -> school("t$index", type = key) }
        chips.forEach { (key, label) ->
            val matched = SchoolsLogic.filter(data, type = key)
            assertEquals("the chip for $label must match its own rows", 1, matched.size)
            assertEquals(key, SchoolsLogic.typeKey(matched.first().type))
            // What the old screen did: hand the label to the filter.
            assertEquals("passing the label itself must match nothing", 0, SchoolsLogic.filter(data, type = label).size)
        }
        assertEquals(3, SchoolsLogic.filter(data, type = SchoolsLogic.ALL).size)
    }

    // (e) heading with zero
    @Test
    fun aFilterThatMatchesNothingStillCountsZero() {
        val ui = SchoolsUi().loaded(rows(4), "2026-12-05").withFilters(Filters(query = "لا يوجد"))
        assertEquals(DirectoryPhase.NO_RESULTS, ui.phase)
        assertEquals("the heading has to say (0), not hide the number", 0, ui.headingCount)
    }

    // (e) single stage and region in the directory contract
    @Test
    fun theCacheReadsTheSingleStageAndRegionForm() {
        val json = """[{"id":"x1","name":"مدرسة","type":"حكومي","stage":"الإعدادي","region":"الجيزة"}]"""
        val payload = SchoolsCache.decode("""{"items":$json,"syncedAt":"2026-12-05"}""")
        assertEquals(1, payload.items.size)
        val row = payload.items.first()
        assertEquals(listOf("الإعدادي"), row.stages)
        assertEquals("الجيزة", row.gov)
        // The list form still wins when both are present.
        val both = SchoolsCache.decode("""{"items":[{"id":"x2","name":"م","stages":["الحضانة","الابتدائي"],"stage":"الثانوي","gov":"القاهرة","region":"الجيزة"}],"syncedAt":""}""")
        assertEquals(listOf("الحضانة", "الابتدائي"), both.items.first().stages)
        assertEquals("القاهرة", both.items.first().gov)
    }

    @Test
    fun aFirstLoadThatFailsIsStateSixAndKeepsNothing() {
        val source = FakeSchoolsSource(rows(2)).apply { directoryFailuresLeft = 1 }
        val ui = runSuspendForTest { loader(source, MemoryStore()).refresh(SchoolsUi()) }
        assertEquals(DirectoryPhase.SOURCE_FAILED, ui.phase)
        assertEquals(SourcePhase.FAILED, ui.source)
        assertEquals(0, ui.rows.size)
    }
}
