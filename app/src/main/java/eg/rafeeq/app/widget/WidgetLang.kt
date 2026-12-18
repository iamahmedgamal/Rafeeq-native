package eg.rafeeq.app.widget

import android.content.Context
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.storage.PrefsStore

/**
 * Widgets and the quick-add popup run without MainActivity, so nothing has
 * loaded the saved language into [Strings.lang] — a fresh process after a
 * reboot or an update rendered every widget in Arabic even for an English
 * user. Every widget entry point calls this first; it reads the same
 * `rfq_lang` key AppSettings writes.
 */
internal fun applySavedLang(context: Context) {
    Strings.lang = PrefsStore(context.applicationContext).get("rfq_lang")
        ?.takeIf { it == "en" || it == "ar" } ?: "ar"
}
