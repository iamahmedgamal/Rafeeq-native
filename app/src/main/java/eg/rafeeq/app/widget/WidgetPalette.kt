package eg.rafeeq.app.widget

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews
import eg.rafeeq.app.R
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.ui.theme.NightModes

/** Resolve the actual stored choice. A RemoteViews host's UI mode is not the app's AMOLED setting.
 * Reapply every surface/ink explicitly so an existing launcher view does not retain the previous palette. */
internal class WidgetPalette private constructor(private val colorContext: Context, val dark: Boolean, val amoled: Boolean) {
    fun color(id: Int): Int = colorContext.getColor(id)
    private fun choose(light: Int, night: Int) = if (dark) night else light
    val prayerScrim: Int get() = if (amoled) R.drawable.rafeeq_widget_black_prayer else choose(
        R.drawable.rafeeq_widget_scrim_explicit_light, R.drawable.rafeeq_widget_scrim_explicit_dark)
    val radioSurface: Int get() = if (amoled) R.drawable.rafeeq_widget_black_surface else choose(
        R.drawable.rafeeq_widget_radio_surface_explicit_light, R.drawable.rafeeq_widget_radio_surface_explicit_dark)
    val expensesSurface: Int get() = if (amoled) R.drawable.rafeeq_widget_black_surface else choose(
        R.drawable.rafeeq_widget_expenses_surface_explicit_light, R.drawable.rafeeq_widget_expenses_surface_explicit_dark)
    val action: Int get() = choose(R.drawable.rafeeq_widget_action_circle_explicit_light, R.drawable.rafeeq_widget_action_circle_explicit_dark)
    val liveDot: Int get() = choose(R.drawable.rafeeq_widget_live_dot_explicit_light, R.drawable.rafeeq_widget_live_dot_explicit_dark)
    val livePill: Int get() = choose(R.drawable.rafeeq_widget_live_pill_explicit_light, R.drawable.rafeeq_widget_live_pill_explicit_dark)

    fun ink(views: RemoteViews, color: Int, vararg ids: Int) {
        ids.forEach { views.setTextColor(it, this.color(color)) }
    }

    fun progress(views: RemoteViews, id: Int) {
        // Before Android 12 the launcher resolves the existing drawable-night resource.
        // API 31+ supports explicit tint actions and restores both tints after a theme switch.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(id, "setProgressTintList", ColorStateList.valueOf(
                if (dark) 0xFFF4B942.toInt() else 0xFFB0700C.toInt()))
            views.setColorStateList(id, "setProgressBackgroundTintList", ColorStateList.valueOf(
                if (dark) 0xFF456A64.toInt() else 0xFFD8E4E1.toInt()))
        }
    }

    fun radioProgress(views: RemoteViews, id: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(id, "setProgressTintList", ColorStateList.valueOf(
                if (dark) 0xFFBDE5D9.toInt() else 0xFF0F766E.toInt()))
            views.setColorStateList(id, "setProgressBackgroundTintList", ColorStateList.valueOf(
                if (dark) 0xFF3D6167.toInt() else 0xFFCFE2DF.toInt()))
        }
    }

    companion object {
        fun of(context: Context): WidgetPalette {
            val mode = runCatching { PrefsStore(context.applicationContext).get("theme") }.getOrNull()
            val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val dark = NightModes.isDark(mode, systemDark)
            val config = Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            return WidgetPalette(context.createConfigurationContext(config), dark, NightModes.isAmoled(mode))
        }

        fun refreshAll(context: Context) {
            // No new repeating alarms/listeners. Only redraw installed widgets on an existing theme transition.
            listOf(
                { PrayerWidgetProvider.refreshAll(context) },
                { RadioWidgetProvider.refreshAll(context) },
                { ExpensesWidgetProvider.refreshAll(context) },
            ).forEach { refresh -> runCatching(refresh).onFailure { android.util.Log.w("RafeeqWidgetTheme", "Widget theme refresh failed", it) } }
        }
    }
}
