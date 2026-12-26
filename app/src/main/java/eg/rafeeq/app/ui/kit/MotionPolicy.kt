package eg.rafeeq.app.ui.kit

/** Pure targets; the actual animations and the Android setting are supplied by RafeeqMotion. */
internal object MotionPolicy {
    fun reduced(scale: Float): Boolean = !scale.isFinite() || scale <= 0f

    fun attentionAllowed(shown: Boolean, alreadyPlayed: Boolean, interacted: Boolean, suppressed: Boolean): Boolean =
        shown && !alreadyPlayed && !interacted && !suppressed

    fun timeIndicatorChanged(previous: String, current: String, suppressed: Boolean): Boolean =
        !suppressed && previous != current

    fun pressTarget(pressed: Boolean, reduced: Boolean, pressedAt: Float): Float =
        if (pressed && !reduced) pressedAt else 1f

    fun tabTarget(active: Boolean, pressed: Boolean, reduced: Boolean): Float = when {
        reduced -> 1f
        pressed -> 0.96f
        active -> 1.06f
        else -> 1f
    }
}
