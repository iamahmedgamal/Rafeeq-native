package eg.rafeeq.app.mushaf

import eg.rafeeq.app.storage.KeyValueStore

/**
 * Local-only reading focus mode state for the Mushaf reader (Item 20):
 * when enabled, hides non-essential reader controls and keeps the page distraction-free.
 */
object FocusModeState {
    const val KEY = "rfq_mushaf_focus_mode_v1"

    fun parse(raw: String?): Boolean = raw?.trim() == "1" || raw?.trim().equals("true", ignoreCase = true)

    fun encode(enabled: Boolean): String = if (enabled) "1" else "0"

    fun read(store: KeyValueStore): Boolean = parse(store.get(KEY))

    fun write(store: KeyValueStore, enabled: Boolean) = store.set(KEY, encode(enabled))

    /**
     * In focus mode, secondary reader toolbars (extra controls, brightness, audio strip) stay hidden
     * even if the user taps to peek at the page header, until focus mode is explicitly exited.
     */
    fun showSecondaryControls(focusMode: Boolean, chromeVisible: Boolean): Boolean =
        chromeVisible && !focusMode
}
