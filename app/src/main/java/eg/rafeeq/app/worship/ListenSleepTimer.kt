package eg.rafeeq.app.worship

/** Pure countdown arithmetic for the audio sleep timer (surah player & Quran radio). */
object ListenSleepTimer {
    val PRESETS_MINUTES = listOf(15, 30, 60)

    fun endTimeMs(nowMs: Long, minutes: Int): Long = nowMs + minutes.coerceAtLeast(1) * 60_000L

    fun remainingSeconds(endsAtMs: Long, nowMs: Long): Long =
        ((endsAtMs - nowMs + 999L) / 1000L).coerceAtLeast(0L)

    fun isExpired(endsAtMs: Long, nowMs: Long): Boolean = nowMs >= endsAtMs

    fun format(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val m = s / 60L
        val r = s % 60L
        return "${m.toString().padStart(2, '0')}:${r.toString().padStart(2, '0')}"
    }
}
