package eg.rafeeq.app.dawn

/**
 * The one answer a key on the 4am screen gives to a press (main, 29 Dec 2026).
 *
 * The keypad is drawn without a ripple on purpose — a ripple at 4am reads as a loading state — and with
 * nothing in its place the key was silent: the only thing that moved was the digit in the field, which is
 * the result, not the acknowledgement. The press now sinks the key and lets it back up.
 *
 * Kept as plain arithmetic, not as a Composable, so the behaviour can be asserted without an emulator:
 * [scale] is the whole state machine and [ANIM_MS] is how fast the answer lands.
 */
object DawnPress {

    /** How far the key sinks while a finger is on it. */
    const val PRESSED_SCALE = 0.96f

    /** How long the sink takes. Short enough that the answer lands inside one press, not after it. */
    const val ANIM_MS = 90

    fun scale(pressed: Boolean): Float = if (pressed) PRESSED_SCALE else 1f
}
