package eg.rafeeq.app.widget

import android.content.Context

/**
 * Widgets and the quick-add popup run without MainActivity, so nothing has
 * loaded the saved language into [Strings.lang] — a fresh process after a
 * reboot or an update rendered every widget in Arabic even for an English
 * user. Every widget entry point calls this first; it reads the same
 * `rfq_lang` key AppSettings writes.
 */
internal fun applySavedLang(context: Context) = eg.rafeeq.app.i18n.NotificationsChrome.syncLang(context)
