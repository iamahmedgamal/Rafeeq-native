package eg.rafeeq.app.debug

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.Log
import android.view.View
import android.graphics.Rect
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.ScrollView
import android.widget.TextView
import eg.rafeeq.app.R
import eg.rafeeq.app.widget.ExpensesWidgetProvider
import eg.rafeeq.app.widget.PrayerWidgetProvider
import eg.rafeeq.app.widget.RadioWidgetProvider
import eg.rafeeq.app.widget.RadioWidgetFrame
import eg.rafeeq.app.widget.RadioWidgetAction
import eg.rafeeq.app.widget.RadioWidgetIndicator
import eg.rafeeq.app.widget.WidgetBounds
import kotlin.math.roundToInt

/**
 * DEBUG ONLY. Shows the three real widgets inside this app at every size, and can also place them on the launcher.
 *
 * Two jobs, and they answer different questions:
 *
 *  - The hosted view ([AppWidgetHost]) is the widget the provider builds, hosted by this app, given explicit content-size options
 *    with zero host inset to match the synthetic dp footprint of 2x2, 4x2, 4x1 (and 4x3
 *    for the prayer widget). That is what lets a reviewer see a size without a launcher, without a resize handle,
 *    and without a second phone.
 *  - The pin button asks the launcher to place the provider's own widget through
 *    [AppWidgetManager.requestPinAppWidget], which proves the widget reaches a real home screen.
 *
 * Neither path draws a widget: the pixels always come from the provider's own RemoteViews.
 *
 * The theme is not switched here. «حسابي → المظهر» owns light/dark/AMOLED, and a second switch would be a second
 * truth; the reviewer changes the theme there and comes back.
 *
 * This activity lives in the debug source set only, so no release artifact can contain it.
 */
class WidgetGalleryActivity : Activity() {

    private lateinit var host: AppWidgetHost
    private lateinit var manager: AppWidgetManager
    private lateinit var status: TextView
    private val slots = mutableListOf<Slot>()
    private var pendingBind: Triple<Slot, WidgetSize, Int>? = null
    private var qaMatrix = false

    private class Slot(
        val key: String,
        val title: String,
        val provider: Class<*>,
        val container: FrameLayout,
        val sizes: List<WidgetSize>,
    ) {
        var widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
        var size: WidgetSize? = null
    }

    private data class WidgetSize(val cols: Int, val rows: Int, val explicitWidth: Int? = null, val explicitHeight: Int? = null) {
        val label: String get() = "$cols×$rows"
        val widthDp: Int get() = explicitWidth ?: (70 * cols - 30).coerceAtLeast(40)
        val heightDp: Int get() = explicitHeight ?: (70 * rows - 30).coerceAtLeast(40)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        manager = AppWidgetManager.getInstance(this)
        host = object : AppWidgetHost(this, HOST_ID) {
            override fun onCreateView(context: android.content.Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo): AppWidgetHostView =
                GalleryHostView(context)
        }
        val qaWidth = intent.getIntExtra("qa_width_dp", 0)
        val qaHeight = intent.getIntExtra("qa_height_dp", 0)
        if (qaWidth in 60..480 && qaHeight in 40..380) {
            showQaMatrix(qaWidth, qaHeight)
            return
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 64, 32, 48)
            setBackgroundColor(Color.WHITE)
        }
        column.addView(TextView(this).apply {
            text = "رفيق — معرض الودجتس (debug فقط)\n" +
                "كل ودجت تحت: اختار المقاس، والودجت الحقيقي بيتعرض جوّه الشاشة بالمقاس ده. " +
                "وزر التثبيت بيحطه على الهوم الحقيقي. الثيم من «حسابي → المظهر»."
            textSize = 15f
            setTextColor(Color.BLACK)
        })
        status = TextView(this).apply {
            text = ""
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, 16, 0, 24)
        }
        column.addView(status)

        addSection(column, "prayer", "ودجت الصلاة", PrayerWidgetProvider::class.java,
            listOf(WidgetSize(2, 2), WidgetSize(4, 2), WidgetSize(4, 1), WidgetSize(4, 3)))
        addSection(column, "radio", "ودجت التلاوة", RadioWidgetProvider::class.java,
            listOf(WidgetSize(2, 2), WidgetSize(4, 2), WidgetSize(4, 1)))
        addSection(column, "expenses", "ودجت المصروفات", ExpensesWidgetProvider::class.java,
            listOf(WidgetSize(2, 2), WidgetSize(4, 2), WidgetSize(4, 1)))

        column.addView(TextView(this).apply {
            text = "تثبيت على الهوم الحقيقي"
            textSize = 15f
            setTextColor(Color.BLACK)
            setPadding(0, 32, 0, 8)
        })
        pinButton(column, "تثبيت ودجت الصلاة على الهوم", PrayerWidgetProvider::class.java, "prayer")
        pinButton(column, "تثبيت ودجت التلاوة على الهوم", RadioWidgetProvider::class.java, "radio")
        pinButton(column, "تثبيت ودجت المصروفات على الهوم", ExpensesWidgetProvider::class.java, "expenses")

        setContentView(ScrollView(this).apply { addView(column) })
        report()
    }

    /** Exact measured bounds on each of the three real providers, in one resource/theme session.
     * Debug-only screenshot harness, no launcher proof or mocked RemoteViews. Grant host binding on isolated AVD only. */
    private fun showQaMatrix(widthDp: Int, heightDp: Int) {
        qaMatrix = true
        actionBar?.hide()
        val size = WidgetSize(4, 2, widthDp, heightDp)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 32.dp(), 0, 2.dp())
            setBackgroundColor(Color.rgb(238, 241, 240))
        }
        status = TextView(this).apply {
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11f)
            setTextColor(Color.BLACK)
            text = (if (intent.getStringExtra("qa_fixture") == "long") "QA long fixture / same provider builders • " else "QA AppWidgetHost • ") + " ${widthDp}×${heightDp}dp • font ${resources.configuration.fontScale} • uiMode ${resources.configuration.uiMode}"
            gravity = Gravity.CENTER
        }
        column.addView(status)
        val selected = intent.getStringExtra("qa_provider") ?: "all"
        for ((key, title, provider) in listOf(
            Triple("prayer", "الصلاة", PrayerWidgetProvider::class.java),
            Triple("radio", "التلاوة", RadioWidgetProvider::class.java),
            Triple("expenses", "المصروفات", ExpensesWidgetProvider::class.java),
        )) {
            if (selected != "all" && selected != key) continue
            column.addView(TextView(this).apply {
                text = "$title · ${widthDp}×${heightDp}dp"
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11f); setTextColor(Color.BLACK)
                gravity = Gravity.CENTER
            })
            val container = FrameLayout(this)
            column.addView(container, LinearLayout.LayoutParams(widthDp.dp(), heightDp.dp()).apply { bottomMargin = 3.dp() })
            slots += Slot(key, title, provider, container, listOf(size))
        }
        setContentView(ScrollView(this).apply { addView(column) })
        column.post { slots.forEach { slot -> show(slot, size) } }
    }

    /** The incoming layout id is conclusive for a single RemoteViews. With a map it is only
     * the default id; also record actual inflated label structure separately. */
    private class GalleryHostView(context: android.content.Context) : AppWidgetHostView(context) {
        var receivedLayoutId: Int? = null
            private set
        override fun updateAppWidget(remoteViews: RemoteViews?) {
            receivedLayoutId = remoteViews?.layoutId
            super.updateAppWidget(remoteViews)
        }
    }

    @Suppress("DEPRECATION")
    private fun logQaGeometry(slot: Slot, view: View, size: WidgetSize) {
        if (view is GalleryHostView) {
            val o = manager.getAppWidgetOptions(slot.widgetId)
            val sizes = if (Build.VERSION.SDK_INT >= 31)
                o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES) else null
            val layout = view.receivedLayoutId?.let { runCatching { resources.getResourceEntryName(it) }.getOrDefault(it.toString()) }
            val root = view.findViewById<View>(R.id.widget_root)
            // R4's card draws its text as bitmaps into ImageViews, so `widget_next_label` is not a TextView in the
            // 4x2 layout. `findViewById<TextView>` compiles to a cast and threw ClassCastException here, which killed
            // the whole QA run before a single shot was taken (run 52107944925, 27 Dec 2026). Read it only when it is
            // one; the log line already tolerates null.
            val label = view.findViewById<View>(R.id.widget_next_label) as? TextView
            Log.i("RafeeqWidgetQA", "${slot.key} id=${slot.widgetId} options=${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)}x${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)}..${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)}x${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)} sizes=$sizes receivedLayout=$layout rootPx=${root?.width}x${root?.height} hostPaddingPx=${view.paddingLeft},${view.paddingTop},${view.paddingRight},${view.paddingBottom} labelMaxLines=${label?.maxLines}")
        }
        val density = resources.displayMetrics.density
        Log.i("RafeeqWidgetQA", "${slot.key} expected=${size.widthDp}x${size.heightDp}dp actual=${view.width / density}x${view.height / density}dp uiMode=${resources.configuration.uiMode} font=${resources.configuration.fontScale}")
        fun walk(child: View) {
            if (child.visibility != View.VISIBLE) return
            if (child is TextView && child.id != View.NO_ID && child.text.isNotBlank()) {
                val visible = Rect()
                val drawn = child.getGlobalVisibleRect(visible)
                val ellipsis = child.layout?.let { l -> (0 until l.lineCount).sumOf { l.getEllipsisCount(it) } } ?: -1
                val name = runCatching { resources.getResourceEntryName(child.id) }.getOrDefault("unknown")
                val layout = child.layout
                val lastEnd = layout?.takeIf { it.lineCount > 0 }?.let { it.getLineEnd(it.lineCount - 1) } ?: -1
                val textHeight = layout?.height ?: -1
                val internalClip = textHeight > child.height - child.totalPaddingTop - child.totalPaddingBottom || lastEnd in 0 until child.text.length
                val loc = IntArray(2).also { child.getLocationOnScreen(it) }
                Log.i("RafeeqWidgetQA", "${slot.key} $name text=${child.text} sizeDp=${child.textSize / density} lines=${child.lineCount} ellipsis=$ellipsis textEnd=$lastEnd/${child.text.length} internalClip=$internalClip at=${loc[0]/density},${loc[1]/density} baseline=${child.baseline/density} measured=${child.width / density}x${child.height / density} visible=${if (drawn) "${visible.width() / density}x${visible.height() / density}" else "none"}")
            }
            if (child is ViewGroup) for (i in 0 until child.childCount) walk(child.getChildAt(i))
        }
        walk(view)
    }

    private fun addSection(parent: LinearLayout, key: String, title: String, provider: Class<*>, sizes: List<WidgetSize>) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(Color.BLACK)
            setPadding(0, 28, 0, 6)
        })
        val container = FrameLayout(this)
        parent.addView(container, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val slot = Slot(key, title, provider, container, sizes)
        slots += slot
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sizes.forEach { size ->
            row.addView(Button(this).apply {
                text = size.label
                setOnClickListener { show(slot, size) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = 12 })
        }
        parent.addView(row)
    }

    private fun pinButton(parent: LinearLayout, label: String, provider: Class<*>, key: String) {
        parent.addView(Button(this).apply {
            text = label
            gravity = Gravity.CENTER
            setOnClickListener { pin(ComponentName(this@WidgetGalleryActivity, provider), key) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 16 })
    }

    /** Bind once per widget, then every size change is instant: the same id is re-rendered at a new footprint. */
    @Suppress("DEPRECATION")
    private fun show(slot: Slot, size: WidgetSize) {
        if (qaMatrix && intent.getStringExtra("qa_fixture") == "long" && slot.key != "prayer") {
            // Debug-only, in-memory originals; no app-store writes, network, or fabricated launcher result.
            // Exercise the exact same RemoteViews builders with a long stress case.
            val bounds = WidgetBounds(size.widthDp, size.heightDp)
            val remote = if (slot.key == "radio") RadioWidgetProvider.buildViews(
                this,
                RadioWidgetFrame(
                    title = "التلاوة",
                    name = "سورة البقرة — تلاوة مرتلة كاملة",
                    sub = "الشيخ محمد صديق المنشاوي — تلاوة مرتلة",
                    glyph = "▶", action = RadioWidgetAction.RESUME,
                    indicator = RadioWidgetIndicator.PROGRESS, progress = 450
                ), false, bounds
            ) else ExpensesWidgetProvider.buildViews(
                this,
                mapOf(
                    "expTodayNum" to "9999999999.99", "expMain" to "12,345,678,901.00",
                    "expBudget" to "من ميزانية الشهر 20,000,000,000.00 ج.م",
                    "expSub" to "إجمالي المصروفات من بداية الشهر"
                ), bounds
            )
            val view = remote.apply(this, slot.container)
            slot.container.removeAllViews()
            slot.container.addView(view, FrameLayout.LayoutParams(size.widthDp.dp(), size.heightDp.dp()))
            view.postDelayed({ logQaGeometry(slot, view, size) }, 1800)
            return
        }
        if (slot.widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            val id = host.allocateAppWidgetId()
            val component = ComponentName(this, slot.provider)
            if (manager.bindAppWidgetIdIfAllowed(id, component)) {
                slot.widgetId = id
                render(slot, size)
                return
            }
            pendingBind = Triple(slot, size, id)
            val bind = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, component)
            }
            try {
                startActivityForResult(bind, REQUEST_BIND)
                status.text = "وافق على حوار النظام لربط ${slot.title}، وبعدها المقاسات بتتغير من غير حوار."
            } catch (e: ActivityNotFoundException) {
                host.deleteAppWidgetId(id)
                pendingBind = null
                status.text = "النظام مش عارض حوار الربط؛ استخدم زرار التثبيت تحت."
            }
            return
        }
        render(slot, size)
    }

    private fun render(slot: Slot, size: WidgetSize) {
        val info: AppWidgetProviderInfo = manager.getAppWidgetInfo(slot.widgetId)
            ?: run { status.text = "${slot.title}: مفيش provider info للـid ${slot.widgetId}."; return }
        slot.container.removeAllViews()
        val view = host.createView(this, slot.widgetId, info)
        // The footprint the provider is told about, and the same footprint on screen: the widget lays itself out
        // from the first, and the frame around it must agree or a screenshot measures the wrong thing.
        // This is a synthetic content-size gallery, not a launcher cell-size simulation.
        // updateAppWidgetSize subtracts default provider padding even when the outer frame is exact.
        // Give both gallery modes the same zero-inset host and explicit content dimensions.
        view.setPadding(0, 0, 0, 0)
        val exact = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, size.widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, size.widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, size.heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, size.heightDp)
            if (Build.VERSION.SDK_INT >= 31) putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES,
                arrayListOf(SizeF(size.widthDp.toFloat(), size.heightDp.toFloat())))
        }
        manager.updateAppWidgetOptions(slot.widgetId, exact)
        view.postDelayed({
            if (slot.size == size && view.parent === slot.container) logQaGeometry(slot, view, size)
        }, 1800)
        slot.container.addView(view, FrameLayout.LayoutParams(size.widthDp.dp(), size.heightDp.dp()))
        slot.size = size
        if (!qaMatrix) status.text = slots.joinToString("\n") { s ->
            "${s.title}: ${s.size?.label ?: "—"} (${s.size?.let { "${it.widthDp}×${it.heightDp}dp" } ?: "not shown"})"
        }
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).roundToInt()

    private fun pin(provider: ComponentName, key: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            status.text = "requestPinAppWidget needs Android 8.0+; this device places widgets from the picker only."
            return
        }
        if (!manager.isRequestPinAppWidgetSupported) {
            status.text = "This launcher does not support pin requests; place the widget from the picker instead."
            return
        }
        val requested = manager.requestPinAppWidget(provider, null, null)
        status.text = if (requested) "Pin requested for $key — confirm the launcher dialog." else "Pin request refused for $key."
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_BIND) return
        val pending = pendingBind ?: return
        pendingBind = null
        val slot = pending.first
        val size = pending.second
        val id = pending.third
        if (resultCode == RESULT_OK) {
            slot.widgetId = id
            render(slot, size)
        } else {
            host.deleteAppWidgetId(id)
            status.text = "الربط اتلغى لـ${slot.title}."
        }
    }

    override fun onStart() {
        super.onStart()
        host.startListening()
    }

    override fun onStop() {
        super.onStop()
        host.stopListening()
    }

    override fun onDestroy() {
        // deleteAppWidgetId is the only cleanup AppWidgetHost offers; a host-wide sweep is not in the SDK surface.
        slots.forEach { if (it.widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) host.deleteAppWidgetId(it.widgetId) }
        super.onDestroy()
    }

    /** What the system actually holds for this app, so a review can prove the providers are installed. */
    private fun report() {
        val names = listOf(
            ComponentName(this, PrayerWidgetProvider::class.java),
            ComponentName(this, RadioWidgetProvider::class.java),
            ComponentName(this, ExpensesWidgetProvider::class.java),
        )
        val installed = manager.installedProviders.map { it.provider }
        status.text = names.joinToString("\n") { provider ->
            val info = manager.installedProviders.firstOrNull { it.provider == provider }
            // The launcher's own numbers for a widget it placed: this is what decides which layout the size map
            // hands back, so a review can read the real box instead of guessing it from a screenshot.
            val density = resources.displayMetrics.density.takeIf { it > 0f } ?: 1f
            fun dp(raw: Int) = Math.round(raw / density)
            val placed = manager.getAppWidgetIds(provider).joinToString(", ") { id ->
                val o = manager.getAppWidgetOptions(id)
                val minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                val maxW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
                val minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                val maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                // Raw and dp both, because the bundle's units differ by launcher: a 250x110dp 4x2 arrives as
                // 750x330 on a 3x screen, and printing only one of the two numbers is how that was misread.
                "#$id raw ${minW}x${maxW} × ${minH}x${maxH} = ${dp(minW)}×${dp(maxH)}dp @${density}x"
            }.ifEmpty { "not placed" }
            val cell = when {
                info == null -> "not installed"
                // targetCell* arrived in API 31; reading it unguarded would throw on an older phone.
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    "declared ${dp(info.minWidth)}×${dp(info.minHeight)}dp, target ${info.targetCellWidth}×${info.targetCellHeight}"
                else -> "declared ${dp(info.minWidth)}×${dp(info.minHeight)}dp"
            }
            "${provider.className.substringAfterLast('.')}: ${if (provider in installed) "installed" else "missing"} ($cell) — $placed"
        }
    }

    companion object {
        private const val HOST_ID = 0x5AFE
        private const val REQUEST_BIND = 0x5AF1
    }
}
