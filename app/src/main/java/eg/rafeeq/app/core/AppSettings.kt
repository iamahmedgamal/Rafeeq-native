package eg.rafeeq.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eg.rafeeq.app.storage.KeyValueStore

/** Theme mode ("theme", RafeeqRoot.jsx), colour theme ("rfq_app_theme", App.jsx 993) and haptic level ("rfq_haptic_level", haptics.js), kept under the legacy keys. */
class AppSettings(private val store: KeyValueStore) {
    companion object {
        val MODES = eg.rafeeq.app.ui.theme.NightModes.ALL.toSet()
        val HAPTIC = setOf("off", "light", "medium", "heavy")
    }
    // No stored choice follows the phone, it does NOT open dark: NightModes.normalise turns a missing value into
    // «تلقائي» (system), so a fresh install on a light phone opens light. A saved choice always wins untouched -
    // normalise is the one place that decides. (The line here used to claim a dark first install; the code never
    // did that, and the wrong claim sent a whole review after a theme bug that was not there.)
    var mode by mutableStateOf(eg.rafeeq.app.ui.theme.NightModes.normalise(store.get("theme"))); private set
    var appTheme by mutableStateOf(store.get("rfq_app_theme") ?: "classic"); private set
    var lang by mutableStateOf(store.get("rfq_lang")?.takeIf { it in setOf("ar","en") } ?: "ar"); private set
    var haptic by mutableStateOf(store.get("rfq_haptic_level")?.takeIf { it in HAPTIC } ?: "light"); private set
    fun chooseMode(v: String) { mode = v; store.set("theme", v) }
    fun chooseAppTheme(v: String) { appTheme = v; store.set("rfq_app_theme", v) }
    fun chooseLang(v: String) { lang = if (v == "en") "en" else "ar"; store.set("rfq_lang", lang); eg.rafeeq.app.i18n.Strings.lang = lang }
    fun chooseHaptic(v: String) { haptic = if (v in HAPTIC) v else "light"; store.set("rfq_haptic_level", haptic) }
    /** App.jsx effectiveTheme: a locked colour theme falls back to classic. */
    fun effectiveTheme(isUnlocked: (String) -> Boolean): String {
        val def = eg.rafeeq.app.profile.AppThemes.all.find { it.id == appTheme } ?: return "classic"
        return if (!def.proOnly || isUnlocked(def.id)) appTheme else "classic"
    }
}
