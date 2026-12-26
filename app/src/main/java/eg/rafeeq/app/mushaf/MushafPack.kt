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

    /** Version to record after a run: only a complete pack earns it, and a
     * refresh that failed on any page earns nothing — the old pages are
     * still complete, so the count alone would falsely claim the new version. */
    fun versionAfterRun(
        cachedPages: Int,
        totalPages: Int = MushafConfig.TOTAL_PAGES,
        installedVersion: Int,
        manifestVersion: Int,
        failedPages: Int = 0,
    ): Int =
        if (cachedPages >= totalPages && failedPages <= 0) {
            maxOf(installedVersion, manifestVersion, BASELINE_VERSION)
        } else installedVersion

    fun percent(done: Int, total: Int): Int =
        if (total <= 0) 0 else (done.coerceIn(0, total) * 100 / total)

    /**
     * Cached-page count the download card should believe. The section
     * screen snapshots the disk count once at composition; while the pack
     * downloads that snapshot goes stale, and when the download completes
     * it still says «not complete» — the card stayed on screen offering a
     * retry for a finished download (2026-12-15). The live pack state is
     * fresher than the snapshot, so the card takes the max of both.
     * [statePages] is the state's own count (Downloading.done,
     * Complete/Incomplete.cachedPages), null while Idle.
     */
    fun effectiveCachedPages(
        snapshotCached: Int,
        statePages: Int?,
        totalPages: Int = MushafConfig.TOTAL_PAGES,
    ): Int = maxOf(snapshotCached, statePages ?: 0).coerceIn(0, totalPages)

    /**
     * Whether the download card shows at all: while pages are missing or
     * a download is running — and never once the pack reports Complete,
     * even if the screen's cached-count snapshot is stale.
     */
    fun showDownloadCard(
        snapshotCached: Int,
        statePages: Int?,
        downloading: Boolean,
        complete: Boolean,
        totalPages: Int = MushafConfig.TOTAL_PAGES,
    ): Boolean =
        !complete &&
            (downloading || effectiveCachedPages(snapshotCached, statePages, totalPages) < totalPages)
    /** Local validation is the source of truth. Unknown and verified zero differ;
     * no historical terminal or progress value may hide recovery or promise
     * all 604 pages. During a run the progress block still renders separately. */
    data class VerifiedCard(
        val cachedPages: Int?,
        val missingPages: Int?,
        val showDownloadCard: Boolean,
    )

    fun verifiedCard(
        diskCount: Int?,
        downloading: Boolean,
        totalPages: Int = MushafConfig.TOTAL_PAGES,
    ): VerifiedCard {
        val verified = diskCount?.coerceIn(0, totalPages)
        return VerifiedCard(verified, verified?.let { totalPages - it },
            downloading || verified == null || verified < totalPages)
    }

    /** The run that is in flight, as the card may speak about it: the pages it has delivered, out of its own total. */
    data class RunProgress(val done: Int, val total: Int)

    /**
     * What the card's title may claim.
     *
     * While a run is in flight the disk count is the count from before it started, so naming a gap from it tells the
     * person the whole Mushaf is missing while the bar says 138 of 604 arrived (main, 26 Dec, from a 495 frame:
     * «المصحف ناقص 604 صفحة من 604» over «بيتحمّل 138 من 604»). A run in flight has no gap to name - it has a
     * progress line, and it is the only thing the title is allowed to say nothing about.
     */
    sealed class CardHeading {
        object Complete : CardHeading()
        object Unknown : CardHeading()
        object InFlight : CardHeading()
        data class Gap(val missing: Int, val total: Int) : CardHeading()
    }

    fun cardHeading(card: VerifiedCard, run: RunProgress?): CardHeading = when {
        run != null -> CardHeading.InFlight
        card.missingPages == null -> CardHeading.Unknown
        card.missingPages == 0 -> CardHeading.Complete
        else -> CardHeading.Gap(card.missingPages, card.cachedPages?.plus(card.missingPages) ?: MushafConfig.TOTAL_PAGES)
    }

}
