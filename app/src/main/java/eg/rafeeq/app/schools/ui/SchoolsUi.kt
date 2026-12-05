package eg.rafeeq.app.schools.ui

import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.SchoolsLogic.School

/**
 * The Schools screen's state, with no Compose in it, so every state the spec lists can be produced
 * by a plain function call and asserted in a unit test.
 */
enum class SourcePhase { IDLE, LOADING, READY, FAILED }
enum class AppendPhase { IDLE, LOADING, FAILED }
enum class CardPhase { CLOSED, BUSY, LOADED, FAILED }
enum class NearestPhase { IDLE, BUSY, RESULT, DENIED, EMPTY, ERROR }

/** The nineteen states of docs/benchmark-spec.md, as the directory area can be in at any moment. */
enum class DirectoryPhase { LOADING, READY, NO_RESULTS, SOURCE_EMPTY, SOURCE_FAILED, OFFLINE_NO_CACHE }

/** The three blocks of the screen's section switch (Schools.jsx SectionSwitch). */
enum class Section { DIR, WIZARD, PORTALS }

data class Filters(
    val type: String = SchoolsLogic.ALL,
    val region: String = SchoolsLogic.ALL,
    val stage: String = SchoolsLogic.ALL,
    val query: String = ""
) {
    val any: Boolean get() = type != SchoolsLogic.ALL || region != SchoolsLogic.ALL || stage != SchoolsLogic.ALL || query.isNotBlank()
}

data class Wizard(
    val flowId: String = SchoolsFlows.all.first().id,
    val checked: Set<String> = emptySet()
) {
    val flow: SchoolsFlows.Flow get() = SchoolsFlows.byId(flowId)
    fun toggle(flowId: String, index: Int, label: String): Wizard {
        val key = SchoolsFlows.docKey(flowId, index, label)
        return copy(checked = if (checked.contains(key)) checked - key else checked + key)
    }
    fun isChecked(flowId: String, index: Int, label: String): Boolean =
        checked.contains(SchoolsFlows.docKey(flowId, index, label))
}

data class SchoolsUi(
    val source: SourcePhase = SourcePhase.IDLE,
    val append: AppendPhase = AppendPhase.IDLE,
    val rows: List<School> = emptyList(),
    val visible: Int = SchoolsLogic.PAGE_SIZE,
    val filters: Filters = Filters(),
    val offline: Boolean = false,
    val cached: Boolean = false,
    val syncedAt: String? = null,
    val card: CardPhase = CardPhase.CLOSED,
    val cardId: String? = null,
    val cardRow: School? = null,
    val nearest: NearestPhase = NearestPhase.IDLE,
    val nearestId: String? = null,
    val nearestKm: Double? = null,
    val nearestMessage: String? = null,
    val wizard: Wizard = Wizard()
) {
    /** The whole loaded set, filtered. The heading count and the paging both read this. */
    val filtered: List<School>
        get() = SchoolsLogic.filter(rows, filters.type, filters.region, SchoolsLogic.ALL, filters.stage, filters.query)

    val shown: List<School> get() = SchoolsLogic.page(filtered, visible)
    val hasMore: Boolean get() = SchoolsLogic.hasMore(filtered, visible)
    val remaining: Int get() = SchoolsLogic.remaining(filtered, visible)

    val phase: DirectoryPhase
        get() = when {
            source == SourcePhase.LOADING && rows.isEmpty() -> DirectoryPhase.LOADING
            source == SourcePhase.FAILED && rows.isEmpty() && !cached ->
                if (offline) DirectoryPhase.OFFLINE_NO_CACHE else DirectoryPhase.SOURCE_FAILED
            rows.isEmpty() && source == SourcePhase.READY -> DirectoryPhase.SOURCE_EMPTY
            rows.isNotEmpty() && filtered.isEmpty() -> DirectoryPhase.NO_RESULTS
            else -> DirectoryPhase.READY
        }

    /** The heading carries a count only when there is a filtered set to count. */
    val headingCount: Int? get() = if (phase == DirectoryPhase.READY) filtered.size else null

    /** A filter change re-filters the full loaded set and resets paging, keeping the search text. */
    fun withFilters(next: Filters): SchoolsUi = copy(filters = next, visible = SchoolsLogic.PAGE_SIZE)

    fun nextPage(): SchoolsUi = copy(visible = SchoolsLogic.nextVisibleCount(visible))

    fun loaded(next: List<School>, syncedAt: String?): SchoolsUi =
        copy(source = SourcePhase.READY, rows = next, cached = false, syncedAt = syncedAt, append = AppendPhase.IDLE)

    fun failed(): SchoolsUi = copy(source = SourcePhase.FAILED)

    fun fromCache(next: List<School>, syncedAt: String?): SchoolsUi =
        copy(source = SourcePhase.READY, rows = next, cached = true, syncedAt = syncedAt)

    fun appended(next: List<School>, syncedAt: String?): SchoolsUi =
        copy(rows = next, append = AppendPhase.IDLE, syncedAt = syncedAt ?: this.syncedAt)

    /** A failed append keeps every loaded row: losing them is a spec failure. */
    fun appendFailed(): SchoolsUi = copy(append = AppendPhase.FAILED)

    fun cardBusy(id: String): SchoolsUi = copy(card = CardPhase.BUSY, cardId = id)
    fun cardLoaded(row: School): SchoolsUi = copy(card = CardPhase.LOADED, cardId = row.id, cardRow = row)
    fun cardFailed(): SchoolsUi = copy(card = CardPhase.FAILED)
    fun cardClosed(): SchoolsUi = copy(card = CardPhase.CLOSED, cardId = null, cardRow = null)

    fun nearestBusy(): SchoolsUi = copy(nearest = NearestPhase.BUSY, nearestMessage = null)
    fun nearestResult(row: School, km: Double): SchoolsUi =
        copy(nearest = NearestPhase.RESULT, nearestId = row.id, nearestKm = km, nearestMessage = null)
    fun nearestDenied(): SchoolsUi = copy(nearest = NearestPhase.DENIED, nearestMessage = SchoolsCopy.NEAREST_DENIED)
    fun nearestEmpty(): SchoolsUi = copy(nearest = NearestPhase.EMPTY, nearestMessage = SchoolsCopy.NEAREST_EMPTY)
}
