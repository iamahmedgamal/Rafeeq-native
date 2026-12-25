package eg.rafeeq.app.widget

import eg.rafeeq.app.i18n.NotificationsChrome

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.os.Build
import android.util.SizeF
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
                ExpensesLog.expensesWidgetData(kv, Instant.now())
            } catch (error: Exception) {
                mapOf("expMain" to NotificationsChrome.trIn(context, "تعذر قراءة المصروفات"))
            }
            val views = if (Build.VERSION.SDK_INT >= 31) {
                RemoteViews(mapOf(
                    SizeF(180f, 80f) to buildViews(context, data, compact = true),
                    SizeF(250f, 110f) to buildViews(context, data, compact = false),
                ))
            } else buildViews(context, data, compactWidgetForLegacy(context, manager, widgetId))
            manager.updateAppWidget(widgetId, views)
        }

        private fun buildViews(context: Context, data: Map<String, String>, compact: Boolean): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.rafeeq_widget_expenses)
            views.setInt(R.id.widget_exp_root, "setLayoutDirection", widgetLayoutDirection())
            val short = compact || context.resources.configuration.fontScale >= 1.5f
            views.setTextViewText(R.id.widget_exp_title, NotificationsChrome.trIn(context, "مصروفاتك"))
            views.setTextViewText(R.id.widget_exp_main, data["expMain"] ?: NotificationsChrome.trIn(context, "افتح رفيق عشان تبدأ"))
            val sub = data["expSub"].orEmpty()
            val today = data["expToday"].orEmpty()
            views.setTextViewText(R.id.widget_exp_sub, sub)
            views.setViewVisibility(R.id.widget_exp_sub, if (short || sub.isEmpty()) View.GONE else View.VISIBLE)
            views.setContentDescription(
                R.id.widget_exp_root,
                listOfNotNull(NotificationsChrome.trIn(context, "مصروفاتك"), data["expMain"], sub, today).filter { it.isNotBlank() }.joinToString("، ")
            )
            views.setTextViewText(R.id.widget_exp_today, today)
            views.setViewVisibility(R.id.widget_exp_today, if (short || today.isEmpty()) View.GONE else View.VISIBLE)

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
