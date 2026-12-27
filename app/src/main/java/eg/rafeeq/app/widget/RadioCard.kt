package eg.rafeeq.app.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.WorshipChrome

internal object RadioCard {
    fun build(context: Context, bounds: WidgetBounds, frame: RadioWidgetFrame, buttonLabel: String): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.rafeeq_widget_radio_4x1)
        val ink = CardInk.of(WidgetPalette.of(context))
        val light = ink.theme == "light"
        views.setInt(R.id.widget_radio_root, "setLayoutDirection", widgetLayoutDirection())
        views.setImageViewResource(R.id.widget_radio_bg, when (ink.theme) {
            "amoled" -> R.drawable.bg_widget_radio_amoled
            "light" -> R.drawable.bg_widget_radio_light
            else -> R.drawable.bg_widget_radio_dark
        })
        val station = frame.name == WorshipChrome.tr(RadioWidgetLogic.RADIO_NAME)
        val english = eg.rafeeq.app.i18n.Strings.lang == "en"
        val title = if (!station) frame.name else if (english) "Quran Radio" else "إذاعة القرآن"
        // Loading and failure messages from the frame win over the standing line.
        val sub = if (station && (frame.idle || frame.action == RadioWidgetAction.STOP))
            (if (english) "Live from Cairo" else "بث مباشر من القاهرة") else frame.sub
        val width = bounds.widthDp - 172f
        views.text(context, R.id.widget_radio_main, title, 19f, true, ink.main, width, 32f)
        views.text(context, R.id.widget_radio_sub,
            if (context.resources.configuration.fontScale >= 1.5f && station && frame.idle) "" else sub,
            12f, false, ink.sub, width, 24f, 2)
        val stops = frame.action == RadioWidgetAction.STOP || frame.action == RadioWidgetAction.CANCEL
        views.setImageViewResource(R.id.widget_radio_btn, when {
            stops && light -> R.drawable.widget_radio_stop_light
            stops -> R.drawable.widget_radio_stop_dark
            light -> R.drawable.widget_radio_play_light
            else -> R.drawable.widget_radio_play_dark
        })
        views.setContentDescription(R.id.widget_radio_btn, buttonLabel)
        val playing = frame.action == RadioWidgetAction.STOP
        views.setViewVisibility(R.id.widget_eq_live, if (playing) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_eq_idle, if (playing) View.GONE else View.VISIBLE)
        // The idle bars read as a live level meter: at full opacity they look like sound is moving (Claude, 27 Dec
        // 2026). Dimmed to 45%, they read as "not playing" without a second drawing.
        if (!playing) views.setInt(R.id.widget_eq_idle, "setImageAlpha", 115)
        if (frame.indicator == RadioWidgetIndicator.PROGRESS) {
            views.setViewVisibility(R.id.widget_radio_progress, View.VISIBLE)
            views.setProgressBar(R.id.widget_radio_progress, RadioWidgetLogic.BAR_MAX, frame.progress, false)
        } else views.setViewVisibility(R.id.widget_radio_progress, View.GONE)
        views.setContentDescription(R.id.widget_radio_root, "$title، $sub")
        return views
    }
}
