package eg.rafeeq.app.debug

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import eg.rafeeq.app.widget.ExpensesWidgetProvider
import eg.rafeeq.app.widget.PrayerWidgetProvider
import eg.rafeeq.app.widget.RadioWidgetProvider

/**
 * DEBUG ONLY. Places the three real widgets on the real home screen so they can be photographed at every size.
 *
 * It does not draw a widget itself and does not simulate one: [AppWidgetManager.requestPinAppWidget] asks the
 * launcher to place the provider's own widget, exactly as a person does from the picker. The gallery only removes
 * the digging (long-press the wallpaper, open Widgets, find Rafeeq, drag), which is the part that is slow by hand
 * and the part a UiAutomator test cannot do reliably across launchers.
 *
 * The theme is not switched here: «حسابي → المظهر» already owns light/dark/AMOLED, and a second switch would be a
 * second truth. The sizes come from the launcher's own resize handles once the widget is placed.
 *
 * This activity lives in the debug source set only, so no release artifact can contain it.
 */
class WidgetGalleryActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            setBackgroundColor(Color.WHITE)
        }
        root.addView(TextView(this).apply {
            text = "رفيق — معرض الودجتس (debug فقط)\nاضغط زر، ووافق على الحوار، والودجت الحقيقي هيتحط على الهوم. " +
                "بعدها غيّر مقاسه من مقابض اللانشر، وغيّر الثيم من «حسابي → المظهر»."
            textSize = 16f
            setTextColor(Color.BLACK)
        })
        status = TextView(this).apply {
            text = ""
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, 24, 0, 24)
        }
        root.addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        pinButton(root, "ودجت الصلاة ٤×٢", PrayerWidgetProvider::class.java, "prayer")
        pinButton(root, "ودجت التلاوة ٤×٢", RadioWidgetProvider::class.java, "radio")
        pinButton(root, "ودجت المصروفات ٤×٢", ExpensesWidgetProvider::class.java, "expenses")
        setContentView(root)
        report()
    }

    private fun pinButton(root: LinearLayout, label: String, provider: Class<*>, id: String) {
        root.addView(Button(this).apply {
            text = label
            gravity = Gravity.CENTER
            setOnClickListener { pin(ComponentName(this@WidgetGalleryActivity, provider), id) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 24 })
    }

    private fun pin(provider: ComponentName, id: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            status.text = "requestPinAppWidget needs Android 8.0+; this device places widgets from the picker only."
            return
        }
        val manager = getSystemService(AppWidgetManager::class.java)
        if (manager == null || !manager.isRequestPinAppWidgetSupported) {
            status.text = "This launcher does not support pin requests; place the widget from the picker instead."
            return
        }
        val requested = manager.requestPinAppWidget(provider, null, null)
        status.text = if (requested) "Pin requested for $id — confirm the launcher dialog." else "Pin request refused for $id."
    }

    /** What the launcher actually holds for this app, so a screenshot session can prove the provider is installed. */
    private fun report() {
        val manager = getSystemService(AppWidgetManager::class.java) ?: return
        val names = listOf(
            ComponentName(this, PrayerWidgetProvider::class.java),
            ComponentName(this, RadioWidgetProvider::class.java),
            ComponentName(this, ExpensesWidgetProvider::class.java),
        )
        val installed = manager.installedProviders.map { it.provider }
        val lines = names.map { provider ->
            val info: AppWidgetProviderInfo? = manager.installedProviders.firstOrNull { it.provider == provider }
            val cell = info?.let { "${it.minWidth}x${it.minHeight}dp" } ?: "not installed"
            "${provider.className.substringAfterLast('.')}: ${if (provider in installed) "installed" else "missing"} ($cell)"
        }
        status.text = lines.joinToString("\n")
    }
}
