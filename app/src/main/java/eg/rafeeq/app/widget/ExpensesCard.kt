package eg.rafeeq.app.widget

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.widget.RemoteViews
import eg.rafeeq.app.R

internal object ExpensesCard {
    /** [amount] is null when today's figure is unavailable; [fallback] then says why. */
    fun build(context: Context, bounds: WidgetBounds, amount: Double?, fallback: String, budget: String): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.rafeeq_widget_expenses_2x2)
        val ink = CardInk.of(WidgetPalette.of(context))
        // Dark theme sits on an ivory receipt, so its text is dark.
        val main = if (ink.theme == "dark") 0xFF123F46.toInt() else ink.main
        val sub = if (ink.theme == "dark") 0xFF355350.toInt() else ink.sub
        val english = eg.rafeeq.app.i18n.Strings.lang == "en"
        views.setInt(R.id.widget_exp_root, "setLayoutDirection", widgetLayoutDirection())
        views.setImageViewResource(R.id.widget_exp_bg, when (ink.theme) {
            "amoled" -> R.drawable.bg_widget_expenses_amoled
            "light" -> R.drawable.bg_widget_expenses_light
            else -> R.drawable.bg_widget_expenses_dark
        })
        views.setImageViewResource(R.id.widget_exp_add,
            if (ink.theme == "light") R.drawable.widget_add_light else R.drawable.widget_add_dark)
        val width = bounds.widthDp - 44f
        val title = if (english) "Today's expenses" else "مصروفات اليوم"
        views.text(context, R.id.widget_exp_title, title, 13f, true, sub, width, 24f)
        val figure: CharSequence = if (amount == null) fallback else {
            // ASCII digits whatever the device locale, and always the two decimals the app and the web show
            // («0.00», main, 27 Dec): a widget that disagrees with the app on money is worse than a wider number.
            val number = java.text.DecimalFormat("#,##0.00", java.text.DecimalFormatSymbols(java.util.Locale.US)).format(amount)
            val unit = if (english) "EGP" else "ج.م"
            SpannableString("$number $unit").apply {
                setSpan(RelativeSizeSpan(0.4f), number.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        views.text(context, R.id.widget_exp_main, figure, if (amount == null) 13f else 40f, true, main, width, 44f,
            if (amount == null) 2 else 1)
        val month = java.text.SimpleDateFormat("LLLL", java.util.Locale(if (english) "en" else "ar")).format(java.util.Date())
        val line = budget.ifEmpty { if (context.resources.configuration.fontScale >= 1.5f) "" else month }
        views.text(context, R.id.widget_exp_sub, line, 11f, false, sub, width, 18f)
        views.setContentDescription(R.id.widget_exp_root, "$title، $figure، $line")
        return views
    }
}
