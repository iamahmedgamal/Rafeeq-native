package eg.rafeeq.app.community

/** A duplicate creation timestamp is not an edit; invalid and earlier stamps are ignored. */
object FeedPresentation {
    fun meaningfulEdit(created: Double, edited: Double): Boolean =
        edited.isFinite() && edited > 0 && (!created.isFinite() || created <= 0 || edited > created)

    /** Motion never changes the hit zone and is suppressed on reduced motion/low-resource devices. */
    fun pressScale(pressed: Boolean, enabled: Boolean, quietMotion: Boolean): Float =
        if (pressed && enabled && !quietMotion) 0.92f else 1f

    fun isCautionTag(id: String): Boolean = id == "warning" || id == "fee_update"
}
