package eg.rafeeq.app.worship.ui

/** The actual finite timeline for a recorded track; radio and unknown streams have no timeline. */
internal data class ListenTimeline(val durationMs: Long?, val positionMs: Long?, val canSeek: Boolean) {
    fun seekTarget(requestMs: Long): Long? =
        if (canSeek) durationMs?.let { requestMs.coerceIn(0L, it) } else null

    companion object {
        fun of(isRadio: Boolean, durationMs: Long, positionMs: Long, seekable: Boolean): ListenTimeline {
            if (isRadio || durationMs <= 0L) return ListenTimeline(null, null, false)
            return ListenTimeline(durationMs, positionMs.coerceIn(0L, durationMs), seekable)
        }
    }
}
