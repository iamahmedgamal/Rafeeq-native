package eg.rafeeq.app.schools.ui

import eg.rafeeq.app.schools.SchoolsCache
import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.SchoolsLogic.School
import eg.rafeeq.app.schools.SchoolsSource
import eg.rafeeq.app.storage.KeyValueStore

/**
 * The Schools screen's loading, with no Compose in it, so the paths that used to be untestable inside the
 * composable are plain calls a test can drive: the first load, the next page, one card, and a retry that must
 * not touch the network.
 *
 * Three rules it exists to enforce:
 * - an offline build never calls the source, not for the directory and not for a card;
 * - a successful sync always writes the cache, including an empty list, so stale rows cannot survive a sync;
 * - a next page asks for the page after the last loaded row and a failure keeps every row already on screen.
 */
class SchoolsLoader(
    private val source: SchoolsSource,
    private val store: KeyValueStore,
    private val stamp: () -> String
) {

    // A new installation can ship newer rows under the same legacy cache key.
    // Only the bundled implementation reads through a warm cache, without a network call.
    fun needsInitialRefresh(empty: Boolean) = refreshOnEntry(empty, source)

    companion object {
        internal fun refreshOnEntry(empty: Boolean, source: SchoolsSource): Boolean =
            empty || source is eg.rafeeq.app.schools.BundledSchoolsSource
    }

    /** The first load. Offline means state 12 when there is no cache to fall back on, and no call at all. */
    suspend fun refresh(ui: SchoolsUi): SchoolsUi {
        if (!source.online()) {
            val offline = ui.copy(offline = true)
            return if (ui.rows.isEmpty()) offline.failed() else offline
        }
        val loading = ui.copy(source = SourcePhase.LOADING, offline = false)
        return source.loadDirectory().fold(
            onSuccess = { rows ->
                if (source is eg.rafeeq.app.schools.BundledSchoolsSource && rows == ui.rows) return ui
                val syncedAt = stamp()
                // Always written: a sync that comes back empty has to clear what the cache held before.
                store.set(SchoolsLogic.CACHE_KEY, SchoolsCache.encode(SchoolsLogic.payload(rows, syncedAt)))
                loading.loaded(rows, syncedAt, rows.size == SchoolsLogic.PAGE_SIZE) // a full page exactly: the bundled directory returns every row at once, and >= left a paging button reading «0 left»
            },
            onFailure = { loading.failed() }
        )
    }

    /**
     * The next page. The cursor is the last row on screen, so the source asks for what comes after it, and a
     * failure leaves the loaded rows alone.
     */
    suspend fun appendPage(ui: SchoolsUi): SchoolsUi {
        if (!source.online()) return ui.copy(append = AppendPhase.FAILED, offline = true)
        // Rows already in hand but not on screen yet: show them and ask the source for nothing.
        if (ui.visible < ui.filtered.size) return ui.nextPage()
        if (!ui.hasMore) return ui
        val loading = ui.copy(append = AppendPhase.LOADING)
        val cursor = ui.rows.lastOrNull()?.id
        return source.loadDirectory(cursor).fold(
            onSuccess = { next ->
                val merged = (ui.rows + next).distinctBy { it.id }
                // A full page means the source may hold more; a short page is the end of the directory.
                loading.appended(merged, stamp(), next.size == SchoolsLogic.PAGE_SIZE)
            },
            onFailure = { loading.appendFailed() }
        )
    }

    /** One card. A failure touches only the card, never the list. */
    suspend fun openCard(ui: SchoolsUi, id: String): SchoolsUi {
        if (!source.online()) return ui.cardFailed().copy(cardId = id)
        return source.loadSchool(id).fold(
            onSuccess = { ui.cardLoaded(it) },
            onFailure = { ui.cardBusy(id).cardFailed() }
        )
    }

    /** The offline retry: re-read what is on the device. Never a network call, even when the source is online. */
    fun retryFromCache(ui: SchoolsUi): SchoolsUi {
        val payload = SchoolsCache.decode(store.get(SchoolsLogic.CACHE_KEY))
        return when {
            payload.items.isNotEmpty() -> ui.fromCache(payload.items, payload.syncedAt)
            !source.online() -> ui.copy(offline = true).failed()
            else -> ui
        }
    }
}
