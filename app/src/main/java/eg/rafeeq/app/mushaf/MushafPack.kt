package eg.rafeeq.app.mushaf

/**
 * Mushaf page pack decision logic (Ahmed final decision, 2026-12-11):
 * the Mushaf is NOT inside the APK (Play 100 MB limit; page images alone
 * are 79.7 MB). On first app open it auto-downloads into app-private
 * storage (filesDir/mushaf — survives APK updates, so updates never
 * re-download it); website and Play variants behave identically.
 *
 * Pure logic, JVM-tested: given how many valid pages are on disk and the
 * installed vs manifest pack versions, decide exactly what to do.
 * Working pages are never deleted to make room for an update: a refresh
 * replaces a page only after its replacement bytes verify (CRC + PNG
 * magic inside [MushafArchive]), and a failed page keeps its old file.
 */
object MushafPackLogic {

    /** Manifest pack id for the Mushaf pages (version field only; pages
     *  themselves come from the pinned quran.app archive, per-page CRC). */
    const val PACK_ID = "mushaf-pages"

    /** Baseline version of the pinned archive when no manifest exists yet. */
    const val BASELINE_VERSION = 1

    /** Approximate download size shown in progress UI (archive bytes). */
    const val APPROX_SIZE_MB = 80

    enum class Action {
        /** Complete and current: do nothing (the APK-update case). */
        NONE,
        /** Nothing on disk: first-open auto-download of all pages. */
        DOWNLOAD,
        /** Partial pack: fetch only the missing pages. */
        RESUME,
        /** Complete but manifest is newer: re-fetch page by page,
         *  replacing each only after its replacement verifies. */
        REFRESH,
    }

    fun decide(
        cachedPages: Int,
        totalPages: Int = MushafConfig.TOTAL_PAGES,
        installedVersion: Int,
        manifestVersion: Int,
    ): Action {
        val cached = cachedPages.coerceIn(0, totalPages)
        return when {
            cached == 0 -> Action.DOWNLOAD
            cached < totalPages -> Action.RESUME
            manifestVersion > installedVersion -> Action.REFRESH
            else -> Action.NONE
        }
    }

    /** Version to record after a run: only a complete pack earns it. */
    fun versionAfterRun(
        cachedPages: Int,
        totalPages: Int = MushafConfig.TOTAL_PAGES,
        installedVersion: Int,
        manifestVersion: Int,
    ): Int =
        if (cachedPages >= totalPages) maxOf(installedVersion, manifestVersion, BASELINE_VERSION)
        else installedVersion

    fun percent(done: Int, total: Int): Int =
        if (total <= 0) 0 else (done.coerceIn(0, total) * 100 / total)
}
