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
            // ASCII digits whatever the device locale. The small card drops the cents when the amount is whole
            // (main, 27 Dec 2026): «0.00» on a 164dp card spends a quarter of the line on two zeros that are not
            // there - 0 is «0», 1250 is «1,250», 1234.56 keeps «1,234.56». No rounding: the number shown is the
            // number in the data. The large card keeps its two decimals, where there is room for them.
            val smallCard = bounds.widthDp <= 170f
            val whole = amount == kotlin.math.floor(amount)
            val pattern = if (smallCard && whole) "#,##0" else "#,##0.00"
            val number = java.text.DecimalFormat(pattern, java.text.DecimalFormatSymbols(java.util.Locale.US)).format(amount)
            val unit = if (english) "EGP" else "ج.م"
            SpannableString("$number $unit").apply {
                setSpan(RelativeSizeSpan(0.4f), number.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        views.text(context, R.id.widget_exp_main, figure, if (amount == null) 13f else 40f, true, main, width, 44f,
            if (amount == null) 2 else 1)
        // One axis for the two lines (main, 27 Dec 2026): the unit rides inside the figure's own bitmap, so a
        // centred bitmap puts the digits half a unit to the start of the title's centre - measured 15dp on the
        // 164dp card. The view is shifted back by half the unit's width, measured from the painter that draws it.
        if (amount != null) {
            val unitPx = WidgetText.bitmap(context, if (english) "EGP" else "ج.م", 40f * 0.4f, true, main, width, 44f, 1).width
            // Measured on the frame (m-wmat-expenses-light-164x168 on 17951cad): the figure's ink ran 143..281 and the
            // title's 99..391, so the figure sat 33px (11dp) short of the axis with a half-unit shift. The padding
            // moves the bitmap by half of itself, so the shift that lands on the axis is the unit's full width.
            val shiftPx = unitPx.toFloat().toInt().coerceAtLeast(0)
            views.setViewPadding(R.id.widget_exp_main, shiftPx, 0, 0, 0)
        }
        val month = java.text.SimpleDateFormat("LLLL", java.util.Locale(if (english) "en" else "ar")).format(java.util.Date())
        val line = budget.ifEmpty { if (context.resources.configuration.fontScale >= 1.5f) "" else month }
        views.text(context, R.id.widget_exp_sub, line, 11f, false, sub, width, 18f)
        views.setContentDescription(R.id.widget_exp_root, "$title، $figure، $line")
        return views
    }
}
