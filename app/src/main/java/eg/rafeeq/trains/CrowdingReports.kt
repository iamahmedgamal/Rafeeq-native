package eg.rafeeq.trains

import java.time.Instant

/**
 * User-reported crowding / seat updates — the honest stand-in for the live
 * seat data no free source provides (see TRAINS_PLAN.md §3).
 *
 * What ENR's API gives us is seats-REMAINING per class at the moment of the
 * read. What it never gives: a live seat MAP, how crowded a coach is, or
 * whether the train is actually running late. Riders on board know those
 * things. This module lets them report them — and treats every report as
 * UNCONFIRMED until moderated, exactly like the React tree's CommunityTransit
 * (Firestore `transitRoutes`, status `unconfirmed`, Google sign-in required,
 * 30-second cooldown between submissions, confirm/report votes via `/api/transit`).
 *
 * Rules:
 * - A report is NEVER shown as fact. Unconfirmed reports are visible only as
 *   "تقرير غير مؤكد من راكب" with a count, and only confirmed ones influence
 *   the crowding badge on a train card.
 * - No anonymous reports: the user must be signed in with Google (same rule as
 *   React). Anonymous users get the sign-in prompt, not the form.
 * - Rate limit: one report per user per 30 s, enforced client-side AND
 *   server-side (the React tree enforces it in `transitModeration` + the API).
 * - Free text is capped at 500 chars; fare claims inside a report are never
 *   displayed until a reviewer verifies them against a source
 *   (React: `fareReviewed()` — an unverified fare is hidden, not shown).
 * - The store behind [CrowdReportStore] is Firestore in the real app
 *   (the React collections are `transitRoutes` / `transitStops`); the Room
 *   table `crowd_reports` is only the offline outbox + confirmed cache.
 * - Reports are labelled as user reports in the Sources tab too
 *   ([SourceEntry.isUserReport] = true) — never as an official source.
 */

enum class CrowdKind { CROWDING, SEATS, DELAY, CORRECTION }

enum class CrowdLevel { EMPTY, SEATS_AVAILABLE, STANDING_ONLY, FULL }

data class CrowdReport(
    val id: String,
    val trainNumber: String,
    val date: String, // yyyy-MM-dd
    val fromId: String,
    val toId: String,
    val kind: CrowdKind,
    /** Structured value: e.g. "crowded" / "seats_available". Free text goes in [note]. */
    val value: String,
    val note: String = "",
    val status: ReportStatus,
    val createdByUid: String,
    val createdAt: Instant,
    val confirmCount: Int = 0,
    val reportCount: Int = 0,
)

enum class ReportStatus { UNCONFIRMED, CONFIRMED, REJECTED }

sealed interface ReportSubmitResult {
    data object Submitted : ReportSubmitResult
    data object Cooldown : ReportSubmitResult        // wait 30 s between submissions
    data object SignInRequired : ReportSubmitResult  // anonymous users cannot report
    data class Rejected(val reasonAr: String) : ReportSubmitResult
}

interface CrowdReportStore {
    /** Confirmed reports for one train + date (what the card badge reads). */
    suspend fun confirmedFor(trainNumber: String, date: String): List<CrowdReport>

    /** Unconfirmed reports, for the "reports awaiting review" count only. */
    suspend fun unconfirmedCount(trainNumber: String, date: String): Int

    suspend fun submit(report: CrowdReport): ReportSubmitResult

    /** One-tap confirm / report, same as React's vote/report actions. */
    suspend fun confirm(reportId: String, uid: String): Boolean
    suspend fun flag(reportId: String, uid: String, reason: String): Boolean
}

/** Crowding badge derived ONLY from confirmed reports. Null = nothing confirmed. */
fun crowdingBadge(reports: List<CrowdReport>): CrowdLevel? {
    val latest = reports.filter { it.kind == CrowdKind.CROWDING }.maxByOrNull { it.createdAt } ?: return null
    return when (latest.value) {
        "empty" -> CrowdLevel.EMPTY
        "seats_available" -> CrowdLevel.SEATS_AVAILABLE
        "standing_only" -> CrowdLevel.STANDING_ONLY
        "full" -> CrowdLevel.FULL
        else -> null
    }
}

fun crowdLevelAr(level: CrowdLevel): String = when (level) {
    CrowdLevel.EMPTY -> "فاضي"
    CrowdLevel.SEATS_AVAILABLE -> "فيه مقاعد"
    CrowdLevel.STANDING_ONLY -> "واقف بس"
    CrowdLevel.FULL -> "مليان"
}
