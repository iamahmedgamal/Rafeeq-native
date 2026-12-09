package eg.rafeeq.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eg.rafeeq.app.storage.KeyValueStore

/** Theme mode ("theme", RafeeqRoot.jsx), colour theme ("rfq_app_theme", App.jsx 993) and haptic level ("rfq_haptic_level", haptics.js), kept under the legacy keys. */
class AppSettings(private val store: KeyValueStore) {
    companion object {
        val MODES = setOf("light", "dark", "amoled", "system")
        val HAPTIC = setOf("off", "light", "medium", "heavy")
    }
    // Item 1 (2026-12-09): the app opens light by default. A saved choice is still respected; "system"
    // only applies when the user picks it in «حسابي».
    var mode by mutableStateOf(store.get("theme")?.takeIf { it in MODES } ?: "light"); private set
    var appTheme by mutableStateOf(store.get("rfq_app_theme") ?: "classic"); private set
    var haptic by mutableStateOf(store.get("rfq_haptic_level")?.takeIf { it in HAPTIC } ?: "light"); private set
    fun chooseMode(v: String) { mode = v; store.set("theme", v) }
    fun chooseAppTheme(v: String) { appTheme = v; store.set("rfq_app_theme", v) }
    fun chooseHaptic(v: String) { haptic = if (v in HAPTIC) v else "light"; store.set("rfq_haptic_level", haptic) }
    /** App.jsx effectiveTheme: a locked colour theme falls back to classic. */
    fun effectiveTheme(isUnlocked: (String) -> Boolean): String {
        val def = eg.rafeeq.app.profile.AppThemes.all.find { it.id == appTheme } ?: return "classic"
        return if (!def.proOnly || isUnlocked(def.id)) appTheme else "classic"
    }
}
