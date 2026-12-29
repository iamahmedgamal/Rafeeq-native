package eg.rafeeq.app.sync

/**
 * Pure sync-health summary for the Account / Data & Sync section:
 * reports last successful sync time, pending local edits count, any active attention warning,
 * and an explicit list of items stored strictly on-device.
 */
object SyncHealthSummary {
    enum class State { HEALTHY, PENDING_CHANGES, ATTENTION_NEEDED, NEVER_SYNCED }

    data class Report(
        val state: State,
        val lastSyncedAtMs: Long?,
        val pendingCount: Int,
        val attentionMessage: String?,
        val deviceOnlyKeys: List<String>,
    )

    val DEVICE_ONLY_KEYS: List<String> = listOf(
        "المسودات والبيانات المؤقتة على الجهاز",
        "إعدادات الإشعارات والأذان المحلية",
        "محتوى المصحف والملفات المحمّلة أوفلاين",
    )

    fun build(
        status: SyncStatus,
        lastSyncedAtMs: Long?,
        pendingCount: Int,
    ): Report {
        val pending = pendingCount.coerceAtLeast(0)
        val msg = status.message?.trim()?.takeIf { it.isNotEmpty() }
        val state = when {
            msg != null -> State.ATTENTION_NEEDED
            pending > 0 -> State.PENDING_CHANGES
            lastSyncedAtMs == null || lastSyncedAtMs <= 0L -> State.NEVER_SYNCED
            else -> State.HEALTHY
        }
        return Report(state, lastSyncedAtMs?.takeIf { it > 0L }, pending, msg, DEVICE_ONLY_KEYS)
    }

    /** Returns a pair of (translation key, optional numeric arg) for human-readable relative sync age. */
    fun lastSyncAge(lastSyncedAtMs: Long?, nowMs: Long): Pair<String, Int?> {
        if (lastSyncedAtMs == null || lastSyncedAtMs <= 0L) return "لم تتم مزامنة بعد" to null
        val diffMin = ((nowMs - lastSyncedAtMs).coerceAtLeast(0L)) / 60_000L
        return when {
            diffMin < 1L -> "منذ لحظات" to null
            diffMin < 60L -> "منذ {n} دقيقة" to diffMin.toInt()
            diffMin < 1440L -> "منذ {n} ساعة" to (diffMin / 60L).toInt()
            else -> "منذ {n} يوم" to (diffMin / 1440L).toInt()
        }
    }
}
