package eg.rafeeq.app.ui.kit

/** Pure targets; the actual animations and the Android setting are supplied by RafeeqMotion. */
internal object MotionPolicy {
    fun reduced(scale: Float): Boolean = !scale.isFinite() || scale <= 0f

    fun pressTarget(pressed: Boolean, reduced: Boolean, pressedAt: Float): Float =
        if (pressed && !reduced) pressedAt else 1f

    fun tabTarget(active: Boolean, pressed: Boolean, reduced: Boolean): Float = when {
        reduced -> 1f
        pressed -> 0.96f
        active -> 1.06f
        else -> 1f
    }
}
