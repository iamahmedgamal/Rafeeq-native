package eg.rafeeq.app.widget

import eg.rafeeq.app.i18n.NotificationsChrome

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import eg.rafeeq.app.R
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.sync.SyncingKeyValueStore
import java.time.Instant

/**
 * Expenses home-screen widget: period total + today, and a + button that opens
 * the quick-add popup ([ExpenseQuickAddActivity]) without opening the app.
 * Reads through the same store and logic as the expenses screen, so the
 * widget can never show a total the app does not hold.
 */
class ExpensesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) render(context, manager, id)
    }

    /**
     * Repaint every placed card when the app itself is replaced. Without this the launcher keeps
     * the RemoteViews it was last handed, so an updated app went on drawing the old layout on
     * every home screen until the person removed and re-added the widget.
     */
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) refreshAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        render(context, manager, appWidgetId)
    }

    companion object {
        private const val REQUEST_ADD = 9912
        private const val REQUEST_OPEN = 9913

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, ExpensesWidgetProvider::class.java))
            if (ids == null) return
            for (id in ids) render(context, manager, id)
        }

        private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            applySavedLang(context)
            val data = try {
                val kv = KvExpenses(SyncingKeyValueStore(PrefsStore(context.applicationContext)))
                // The month's budget the person set in «مصروفاتك», read through the same key the budget
                // panel writes, so the card shows the real limit and never a made-up one.
                val limit = eg.rafeeq.app.expenses.BudgetTotals
                    .positiveEditableAmount(kv.get("rfq_monthly_budget_limit"))
                // Show a budget only when there is a real positive limit; do not add a no-budget row.
                val budgetLine = if (limit != null) {
                    eg.rafeeq.app.i18n.ExpensesChrome.tr(
                        "من ميزانية الشهر {limit} ج.م",
                        mapOf("limit" to ExpensesLog.fmtMoney(limit))
                    )
                } else ""
                ExpensesLog.expensesWidgetData(kv, Instant.now()) + mapOf("expBudget" to budgetLine)
            } catch (error: Exception) {
                mapOf("expMain" to NotificationsChrome.trIn(context, "تعذر قراءة المصروفات"))
            }
            val placed = widgetPlacedBounds(context, manager.getAppWidgetOptions(widgetId))
            val fallback = listOf(WidgetBounds(146, 40), WidgetBounds(146, 60), WidgetBounds(146, 110),
                WidgetBounds(250, 110), WidgetBounds(250, 160))
            val views = responsiveWidgetViews(placed, fallback, WidgetBounds(146, 60)) { bounds ->
                buildViews(context, data, bounds)
            }
            manager.updateAppWidget(widgetId, views)
        }

        internal fun buildViews(context: Context, data: Map<String, String>, bounds: WidgetBounds): RemoteViews {
            val fontScale = context.resources.configuration.fontScale
            val short = bounds.short || (bounds.heightDp < 160 && fontScale >= 1.3f) || (bounds.heightDp < 220 && fontScale >= 1.5f)
            val shallow = bounds.heightDp < 52
            val narrow = bounds.narrow
            val layout = when {
                shallow -> R.layout.rafeeq_widget_expenses_shallow
                bounds.short || (!narrow && !WidgetLayoutPolicy.expensesTall(bounds, fontScale)) -> R.layout.rafeeq_widget_expenses
                narrow -> R.layout.rafeeq_widget_expenses_small
                else -> R.layout.rafeeq_widget_expenses_tall
            }
            val views = RemoteViews(context.packageName, layout)
            val palette = WidgetPalette.of(context)
            views.setInt(R.id.widget_exp_root, "setBackgroundResource", palette.expensesSurface)
            views.setInt(R.id.widget_exp_add, "setBackgroundResource", palette.action)
            palette.ink(views, R.color.widget_text_primary, R.id.widget_exp_main)
            palette.ink(views, R.color.widget_text_secondary, R.id.widget_exp_title, R.id.widget_exp_sub, R.id.widget_exp_today)
            palette.ink(views, R.color.widget_action_ink, R.id.widget_exp_add)
            views.setInt(R.id.widget_exp_root, "setLayoutDirection", widgetLayoutDirection())
            views.setInt(R.id.widget_exp_icon, "setBackgroundResource",
                if (palette.dark) R.drawable.rafeeq_widget_icon_tile_dark else R.drawable.rafeeq_widget_icon_tile)
            views.setInt(R.id.widget_exp_icon, "setColorFilter",
                if (palette.dark) 0xFFFFFFFF.toInt() else 0xFF0F766E.toInt())
            views.setImageViewResource(R.id.widget_exp_divider,
                if (palette.dark) R.drawable.rafeeq_widget_divider_dark else R.drawable.rafeeq_widget_divider)
            palette.ink(views, R.color.widget_text_secondary, R.id.widget_exp_month)
            val monthLocale = java.util.Locale(if (eg.rafeeq.app.i18n.Strings.lang == "en") "en" else "ar")
            views.setTextViewText(R.id.widget_exp_month, java.text.SimpleDateFormat("LLLL", monthLocale).format(java.util.Date()))
            views.setViewVisibility(R.id.widget_exp_month,
                if (bounds.narrow || fontScale >= 1.5f) View.GONE else View.VISIBLE)
            val title = if (eg.rafeeq.app.i18n.Strings.lang == "en") "Today's expenses" else "مصروفات اليوم"
            views.setTextViewText(R.id.widget_exp_title, title)
            val sub = data["expSub"].orEmpty()
            // Use the expense model's explicit no-records message; a legitimate net-zero period
            // must still show the real total and today, not be mistaken for an empty account.
            val empty = data["expPeriodStart"]?.let { date ->
                sub == eg.rafeeq.app.i18n.ExpensesChrome.tr("من {start} · لسه مفيش مصروفات", mapOf("start" to ExpensesLog.fmtDay(date)))
            } == true
            // The amount is the card's headline in every state, empty account included: the design
            // reads «0 ج.م» with the budget under it, and «لسه مفيش مصروفات» belongs on the day line.
            val dailyAmount = data["expTodayNum"]?.toDoubleOrNull()?.takeIf { it.isFinite() }
            val main = dailyAmount?.let { eg.rafeeq.app.i18n.ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ExpensesLog.fmtMoney(it))) }
                ?: data["expMain"] ?: NotificationsChrome.trIn(context, "افتح رفيق عشان تبدأ")
            // The currency is set smaller than the figure, as on the board.
            val styled = android.text.SpannableString(main)
            val unit = main.indexOf("ج.م")
            if (unit > 0) styled.setSpan(android.text.style.RelativeSizeSpan(0.5f), unit, unit + 3,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            views.setTextViewText(R.id.widget_exp_main, styled)
            views.setViewVisibility(R.id.widget_exp_title, if (shallow) View.GONE else View.VISIBLE)
            // Main's decision (27 Dec): a divider, no budget figures, until he signs the widget's own
            // expenses data off. The line is still read above; only its display is switched off here.
            val budgetLine = ""
            val detail = when {
                dailyAmount == null -> ""
                budgetLine.isNotEmpty() -> budgetLine
                empty -> if (eg.rafeeq.app.i18n.Strings.lang == "en") "Tap + to add an expense"
                else "اضغط + وسجّل أول مصروف"
                else -> sub
            }
            views.setTextViewText(R.id.widget_exp_sub, detail)
            val showDetail = !short && !narrow && detail.isNotEmpty() && fontScale < 1.5f &&
                (bounds.heightDp >= 160 || detail.length <= 32)
            views.setViewVisibility(R.id.widget_exp_sub, if (showDetail) View.VISIBLE else View.GONE)
            // An empty account says so on the day line, the way the design draws it, instead of
            // dropping the line and leaving the card with a bare total.
            val todayLine = if (empty) (if (eg.rafeeq.app.i18n.Strings.lang == "en") "No expenses today yet" else "لسه مفيش مصروفات النهاردة") else if (dailyAmount == null) "" else if (eg.rafeeq.app.i18n.Strings.lang == "en") "Period: ${data["expMain"].orEmpty()}" else "إجمالي الفترة: ${data["expMain"].orEmpty()}"
            views.setTextViewText(R.id.widget_exp_today, todayLine)
            val showTodayLine = !short && todayLine.isNotEmpty()
            views.setViewVisibility(R.id.widget_exp_today, if (showTodayLine) View.VISIBLE else View.GONE)
            // TalkBack retains full amount and optional context even when visual space requires omission.
            // No duplicate invented amount; optional details remain available without forcing tiny text.
            views.setContentDescription(
                R.id.widget_exp_root,
                listOf(title, main, detail, todayLine)
                    .filter { it.isNotBlank() }.joinToString("، ")
            )
            // Launcher resources follow the launcher language; the button follows the user's app language.
            views.setContentDescription(R.id.widget_exp_add, eg.rafeeq.app.i18n.ExpensesChrome.tr("سجّل مصروف"))

            val addIntent = Intent(context, ExpenseQuickAddActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            views.setOnClickPendingIntent(
                R.id.widget_exp_add,
                PendingIntent.getActivity(
                    context, REQUEST_ADD, addIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.putExtra("rafeeq_route", "expenses")
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (launch != null) {
                views.setOnClickPendingIntent(
                    R.id.widget_exp_root,
                    PendingIntent.getActivity(
                        context, REQUEST_OPEN, launch,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
            return views
        }
    }
}
