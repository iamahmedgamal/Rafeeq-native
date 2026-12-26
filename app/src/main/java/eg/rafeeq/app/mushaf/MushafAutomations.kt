package eg.rafeeq.app.mushaf

/**
 * Free automations for the Mushaf / worship area (Ahmed, 2026-12-09
 * 19:41 EET — automations are welcome as long as they are free: no paid
 * subscriptions, nothing that blocks Play publication).
 *
 * This file is the DESIGN + the pure decision logic. The scheduling itself
 * (WorkManager periodic work / AlarmManager exact alarms) lives in the app
 * module — WorkManager is free AndroidX, Play-safe, and the standard way
 * to run deferrable background work; exact prayer alarms use
 * AlarmManager.setExactAndAllowWhileIdle with the SCHEDULE_EXACT_ALARM
 * permission the user grants. No new paid SDK is introduced anywhere.
 *
 * Three automations, each gated on conditions the user can see and stop:
 *
 * 1) SILENT OFFLINE PREP — next pages + current surah audio, on Wi-Fi only.
 *    Trigger: the reader opens, or a periodic maintenance run.
 *    Does: prefetch the next N pages after the resume page (default 10)
 *    and the current surah's per-ayah audio for the selected reciter.
 *    Gates (all must hold): Wi-Fi connected, battery not low, user has not
 *    disabled "التحميل التلقائي", and the pages/audio are not already
 *    cached. Never on mobile data — a 604-page download on a metered
 *    connection is the kind of surprise that gets an app uninstalled.
 *    Source check: page SVGs — verified live (jsDelivr/raw GitHub);
 *    audio — verified live (EveryAyah/quranicaudio). No blocker.
 *
 * 2) WIRD + RESUME REMINDERS — gentle, notification-settings-respecting.
 *    Trigger: once a day at the user's chosen hour (default: after Fajr,
 *    the time Phase 1 already computes), ONLY if the user has not read
 *    today and has not disabled reminders.
 *    Does: one quiet notification — "وردك اليومي بانتظارك — كمّل من صفحة
 *    X" — that deep-links to the resume page. One per day, never repeated
 *    after the user opens the reader, never sent if notifications are
 *    disabled (the scheduler checks the channel + POST_NOTIFICATIONS
 *    grant first and silently skips). No sound/vibration escalation.
 *    Source check: needs nothing external — resume page + date come from
 *    [MushafSettings] and the clock. No blocker.
 *    Explicit NON-goal: no streak-shaming ("فاتك 3 أيام"), no multiple
 *    daily nudges, no reminder while the user is already reading.
 *
 * 3) NEW-MONTH PRAYER-TIMES REFRESH — automatic, invisible.
 *    Trigger: on app start when the cached month != current month, plus
 *    a monthly periodic run.
 *    Does: fetch the month's timings for the user's saved city/method and
 *    replace the cache. Verified free source: AlAdhan
 *    (api.aladhan.com/v1/calendarByCity/{year}/{month}?city=…&method=…),
 *    probed live 2026-12-09: 200, 31 days for 2026/12 Cairo. No key, no
 *    quota that matters for one user. Hijri month-start ("بداية الشهر
 *    الهجري" dashboard item) comes from the same response's hijri dates.
 *    Fallback: if the fetch fails, the previous month stays and the next
 *    app start retries — the user never sees a blank prayer screen.
 *    Source check: verified live. No blocker.
 *
 * BLOCKERS (recorded honestly instead of assumed):
 *  - The PNG page-image automation (prefetching printed PNG pages) is
 *    BLOCKED on the unverified files.quran.app URL — the prefetcher only
 *    handles the verified SVG pages until a PNG pattern verifies.
 *  - Per-ayah tap targets in the reader are LIVE since 2026-12-10, not
 *    blocked: the ayahinfo DB rides inside the pages archive and the tap
 *    gesture is wired in [MushafReaderScreen] / [MushafReader.tapImageAt]
 *    — no automation can (or needs to) create coordinates that now exist.
 *    Word highlights are live at the store ([MushafAyahinfo] /
 *    [MushafReader.highlightsForPage]) but no overlay draws them on the
 *    page yet — that is UI work, not a data blocker.
 *  - Exact prayer-time alarms on Android 12+ need the user to grant
 *    SCHEDULE_EXACT_ALARM (a system settings toggle, not a Play policy
 *    problem). If denied, alarms fall back to inexact windows — the
 *    automation still works, just less punctual. That is a UX caveat,
 *    not a blocker.
 *  - Doze/App Standby can defer WorkManager runs; maintenance windows
 *    are therefore "within the next day", never "at exactly 03:00".
 *    The design promises "soon", never "at 03:00 sharp".
 */
object MushafAutomations {

    /** Conditions under which silent prep may run. All must hold. */
    data class PrepConditions(
        val wifiConnected: Boolean,
        val batteryNotLow: Boolean,
        val autoDownloadEnabled: Boolean,
        val notificationsAllowed: Boolean // only relevant for reminders
    )

    /**
     * Which pages the silent prep should fetch, given the resume page.
     * The next [ahead] pages after [resumePage], capped at 604, minus
     * pages already cached. Pure logic — the caller does the downloading
     * via [MushafDownloader.downloadRange] on Wi-Fi.
     */
    fun pagesToPrefetch(
        resumePage: Int,
        cachedPages: Set<Int>,
        ahead: Int = 10
    ): List<Int> {
        val start = resumePage.coerceIn(1, MushafConfig.TOTAL_PAGES)
        val end = (start + ahead).coerceAtMost(MushafConfig.TOTAL_PAGES)
        return (start..end).filter { it !in cachedPages }
    }

    /**
     * Which per-ayah audio files the silent prep should fetch for the
     * current surah: one URL per ayah (primary host; mirrors are tried
     * at play time, not prefetched — prefetching both doubles the data).
     * No reciter is per-surah-only any more ([MushafReciters]: the muallim
     * has per-ayah files too), so every reciter prefetches per-ayah.
     */
    fun surahAudioToPrefetch(
        reciter: MushafReciters.Reciter,
        surah: Int,
        ayahCount: Int
    ): List<String> {
        if (ayahCount < 1) return emptyList()
        return (1..ayahCount).map { ayah ->
            MushafReciters.ayahAudioUrls(reciter, surah, ayah).first()
        }
    }

    /** True when a daily wird reminder may be shown today. */
    fun shouldRemindWird(
        conditions: PrepConditions,
        lastReadDayMillis: Long?,
        todayStartMillis: Long,
        remindersEnabled: Boolean,
        nowMillis: Long
    ): Boolean {
        if (!remindersEnabled) return false
        if (!conditions.notificationsAllowed) return false
        // Already read today → no reminder. Never nudge a reader who read.
        if (lastReadDayMillis != null && lastReadDayMillis >= todayStartMillis) return false
        // Quiet hours are enforced by the scheduler (user's chosen hour);
        // this function only answers "is today still unreminded".
        return nowMillis >= todayStartMillis
    }

    /** True when the cached prayer month is stale and must be refreshed. */
    fun shouldRefreshPrayerMonth(cachedYearMonth: String?, nowYearMonth: String): Boolean =
        cachedYearMonth != nowYearMonth

    /** AlAdhan month-calendar URL for the auto-refresh (verified live). */
    fun prayerMonthUrl(city: String, country: String, method: Int, year: Int, month: Int): String =
        "https://api.aladhan.com/v1/calendarByCity/$year/$month" +
            // Encoded (main, 24 Dec): an Arabic city name or one with a space went into the URL raw, and the
            // request came back empty - the month never refreshed for those places.
            "?city=${java.net.URLEncoder.encode(city, "UTF-8")}" +
            "&country=${java.net.URLEncoder.encode(country, "UTF-8")}&method=$method"
}
