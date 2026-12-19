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
    val area: String = SchoolsLogic.ALL,
    val stage: String = SchoolsLogic.ALL,
    val query: String = ""
) {
    val any: Boolean get() = type != SchoolsLogic.ALL || region != SchoolsLogic.ALL || area != SchoolsLogic.ALL || stage != SchoolsLogic.ALL || query.isNotBlank()
}

data class Wizard(
    // Item 19 (2026-12-09): no default flow — the case comes first. Steps and docs render only after
    // the user picks a case; until then the wizard shows the picker and a hint.
    val flowId: String? = null,
    val checked: Set<String> = emptySet()
) {
    val flow: SchoolsFlows.Flow? get() = flowId?.let { SchoolsFlows.byId(it) }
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
    /** True when the last directory page came back full, so the source may still hold more than we loaded. */
    val sourceHasMore: Boolean = false,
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
    /** The whole loaded set, filtered. Lazy per state instance: phase/shown/heading/hasMore/remaining each read it in one composition, and the getter re-filtered every row each time. */
    val filtered: List<School> by lazy {
        SchoolsLogic.filter(rows, filters.type, filters.region, filters.area, filters.stage, filters.query)
    }

    /** Area chips for the current region, «الكل» first; rebuilt whenever rows or region change. */
    val areaOptions: List<String> by lazy { SchoolsLogic.areaOptions(rows, filters.region) }

    val shown: List<School> get() = SchoolsLogic.page(filtered, visible)
    /** The "عرض المزيد" button: more loaded rows than shown, or a full last page meaning the source has more. */
    val hasMore: Boolean get() = SchoolsLogic.hasMore(filtered, visible) || sourceHasMore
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

    /**
     * The heading carries a count when there is a loaded set to count, including zero: a filter that matches
     * nothing has to say (0), not hide the number and leave the heading looking like it never loaded.
     */
    val headingCount: Int? get() = if (rows.isNotEmpty()) filtered.size else null

    /**
     * A filter change re-filters the full loaded set and resets paging, keeping the search text.
     * Changing region resets area to «الكل» — an area from the old region can never match there —
     * and an area no longer offered by the loaded rows also falls back to «الكل».
     */
    fun withFilters(next: Filters): SchoolsUi {
        val regionChanged = next.region != filters.region
        val offered = SchoolsLogic.areaOptions(rows, next.region)
        val area = if (regionChanged || next.area !in offered) SchoolsLogic.ALL else next.area
        return copy(filters = next.copy(area = area), visible = SchoolsLogic.PAGE_SIZE)
    }

    fun nextPage(): SchoolsUi = copy(visible = SchoolsLogic.nextVisibleCount(visible))

    fun loaded(next: List<School>, syncedAt: String?, sourceHasMore: Boolean = false): SchoolsUi =
        copy(
            source = SourcePhase.READY, rows = next, cached = false, syncedAt = syncedAt,
            append = AppendPhase.IDLE, sourceHasMore = sourceHasMore
        )

    fun failed(): SchoolsUi = copy(source = SourcePhase.FAILED)

    fun fromCache(next: List<School>, syncedAt: String?): SchoolsUi =
        copy(source = SourcePhase.READY, rows = next, cached = true, syncedAt = syncedAt, sourceHasMore = false)

    fun appended(next: List<School>, syncedAt: String?, sourceHasMore: Boolean): SchoolsUi =
        copy(
            rows = next, visible = next.size, append = AppendPhase.IDLE,
            syncedAt = syncedAt ?: this.syncedAt, sourceHasMore = sourceHasMore
        )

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
