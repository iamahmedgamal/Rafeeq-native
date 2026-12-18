package eg.rafeeq.app.worship.ui

/**
 * What a launch does with cached prayer days.
 *
 * The cache is the offline fallback, never a reason to skip the fetch: a cached day can be yesterday's, and a
 * screen left open across midnight would keep showing it as today's. So a launch always fetches, and the cache
 * decides only what is on screen while the fetch runs and what stays there when it fails.
 */
object PrayerLaunch {
    /** True whatever the cache holds. The parameter exists so the rule is stated against the cache, not ignored. */
    fun fetches(cachedDays: Int): Boolean = true
}
