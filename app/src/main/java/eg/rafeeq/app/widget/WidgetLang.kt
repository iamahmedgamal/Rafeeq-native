package eg.rafeeq.app.widget

import android.content.Context
import android.content.res.Configuration
import android.appwidget.AppWidgetManager
import android.view.View

/**
 * Widgets and the quick-add popup run without MainActivity, so nothing has
 * loaded the saved language into [Strings.lang] — a fresh process after a
 * reboot or an update rendered every widget in Arabic even for an English
 * user. Every widget entry point calls this first; it reads the same
 * `rfq_lang` key AppSettings writes.
 */
internal fun applySavedLang(context: Context) = eg.rafeeq.app.i18n.NotificationsChrome.syncLang(context)

/** Widgets are inflated by the launcher; set their direction from the app's saved language. */
internal fun widgetLayoutDirection(): Int =
    if (eg.rafeeq.app.i18n.Strings.lang == "en") View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL

/** Pre-Android 12 options describe both orientations, not a single size. */
internal fun compactWidgetForLegacy(context: Context, manager: AppWidgetManager, widgetId: Int): Boolean {
    val options = manager.getAppWidgetOptions(widgetId) ?: return false
    val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val width = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return (width > 0 && width < 250) || (height > 0 && height < 110)
}

/** Two-column, two-row launcher footprint; old launchers report orientation-specific options. */
internal fun tallNarrowWidgetForLegacy(context: Context, manager: AppWidgetManager, widgetId: Int): Boolean {
    val options = manager.getAppWidgetOptions(widgetId) ?: return false
    val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val width = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return width in 110..249 && height >= 110
}
