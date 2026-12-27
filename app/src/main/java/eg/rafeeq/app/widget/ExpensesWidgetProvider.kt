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
                    // Whole pounds on the card (Claude, 27 Dec 2026): «من 25,000 ج.م», not «25,000.00». The
                    // decimals belong to a ledger line, not to a one-line hint on a widget.
                    eg.rafeeq.app.i18n.ExpensesChrome.tr(
                        "من ميزانية الشهر {limit} ج.م",
                        mapOf("limit" to String.format(java.util.Locale.US, "%,.0f", limit))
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
            if (bounds.heightDp >= 110) {
                val card = ExpensesCard.build(context, bounds,
                    data["expTodayNum"]?.toDoubleOrNull()?.takeIf { it.isFinite() },
                    ExpensesLog.fmtMoneyShortText(data["expMain"]) ?: NotificationsChrome.trIn(context, "افتح رفيق عشان تبدأ"),
                    data["expBudget"].orEmpty())
                card.setOnClickPendingIntent(R.id.widget_exp_add, PendingIntent.getActivity(context, REQUEST_ADD,
                    Intent(context, ExpenseQuickAddActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?.putExtra("rafeeq_route", "expenses")
                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    ?.let { card.setOnClickPendingIntent(R.id.widget_exp_root, PendingIntent.getActivity(context, REQUEST_OPEN, it,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)) }
                return card
            }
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
            // «0» not «0.00» on the card (Claude, 27 Dec 2026): a zero with cents reads as a calculator. The
            // decimals stay for an amount that actually has piastres, and the data map keeps the legacy format.
            val main = dailyAmount?.let { eg.rafeeq.app.i18n.ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ExpensesLog.fmtMoneyShort(it))) }
                ?: ExpensesLog.fmtMoneyShortText(data["expMain"]) ?: NotificationsChrome.trIn(context, "افتح رفيق عشان تبدأ")
            views.setTextViewText(R.id.widget_exp_main, main)
            views.setViewVisibility(R.id.widget_exp_title, if (shallow) View.GONE else View.VISIBLE)
            val budgetLine = data["expBudget"].orEmpty()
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
            val todayLine = if (empty) eg.rafeeq.app.i18n.HomeProfileChrome.tr("لسه مفيش مصروفات") else if (dailyAmount == null) "" else if (eg.rafeeq.app.i18n.Strings.lang == "en") "Period: ${data["expMain"].orEmpty()}" else "إجمالي الفترة: ${data["expMain"].orEmpty()}"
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
