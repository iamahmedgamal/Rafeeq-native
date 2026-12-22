package eg.rafeeq.app.core

/**
 * Which presses buzz, and how hard (plan 4.5).
 *
 * Two rules, both from Ahmed: a confirmation gets a tick, a tab switch does not — switching tabs is navigation, and
 * a buzz on every tab press turns the whole phone into a metronome. And the tick obeys the level in
 * `AppSettings.HAPTIC` ("off" means silence, not a lighter buzz), because a setting that only changes the strength
 * of something the user turned off is not a setting.
 *
 * This object is the decision only. The vibration itself is [AndroidNotifActions.haptic]'s job — the platform's own
 * effect, silent when the system switch is off, and silent on a device without a vibrator.
 */
enum class HapticAction {
    /** Sending something that leaves the phone: a message, a report, an answer. */
    SEND,
    /** Saving locally: an expense, a setting, a note. */
    SAVE,
    /** A barcode or a card was read. */
    SCAN,
    /** A seat, a table or a trip was reserved. */
    BOOK,
    /** Money moved. */
    PAY,
    /** A deletion the user had to confirm. */
    DELETE_CONFIRM,

    /** Moving between tabs. Navigation, never a confirmation. */
    TAB_SWITCH,
}

object Haptics {

    /** The level values the setting accepts, in the app's own vocabulary. */
    val LEVELS = setOf("off", "light", "medium", "heavy")

    /**
     * True when this press should tick. [level] is the stored setting; anything unrecognised reads as "light", the
     * same way [AppSettings] reads it, so a corrupted preference cannot silence the app.
     */
    fun shouldConfirm(level: String, action: HapticAction): Boolean {
        if (action == HapticAction.TAB_SWITCH) return false
        return level.trim().lowercase() != "off"
    }
}
