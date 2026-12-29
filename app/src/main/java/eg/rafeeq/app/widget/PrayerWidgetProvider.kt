package eg.rafeeq.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import eg.rafeeq.app.R
import eg.rafeeq.app.core.ArabicDigits
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.notif.ReplanWork
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.worship.RamadanCountdown

/**
 * The home-screen prayer widget. It draws the snapshot the app writes; with no known place it
 * shows Cairo explicitly labelled «القاهرة · افتراضي» with real Cairo times (Ahmed 2026-12-17),
 * and a known city anywhere keeps its own place, zone and clock.
 */
class PrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) render(context, manager, id)
    }

    /**
     * A resize must redraw in the new shape at once. Without this the old layout
     * stayed stretched into the new bounds until the next minute alarm - a 4x3
     * placed over a 4x2 kept the 4x2 hero with a void under it and none of the
     * six rows (Ahmed, 2026-12-18).
     */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        newOptions: android.os.Bundle
    ) {
        render(context, manager, widgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            // An app update clears every alarm the app armed and leaves the last snapshot on disk, so a repaint
            // alone would redraw the previous day's times and Hijri date next to today's clock. ReplanWork.now
            // refills the data through the one writer (fresh times for today, then the card) and re-arms the
            // alarms; the repaint runs first so the card is never blank while that happens.
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                refreshAll(context)
                ReplanWork.now(context)
            }
            ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> refreshAll(context)
        }
    }

    companion object {
        const val PREFS = "rafeeq_widget"
        const val KEY_SNAPSHOT = "snapshot"
        /** "file:<path>" for a picture the dashboard pushed, empty for the default preset. */
        const val KEY_BG = "bg"
        const val ACTION_REFRESH = "eg.rafeeq.app.widget.REFRESH"
        private const val REQUEST_REFRESH = 9911
        private const val STALE_RECHECK_MILLIS = 15L * 60L * 1000L

        private val MERIDIEM_COLOR = 0xFF7FE3C4.toInt()
        /**
         * The next-time pill is Afternoon Sun #F4B942 in every layout, so its
         * meridiem («ظهرًا»/«ص»/«م») cannot take the mint above: #7FE3C4 on
         * #F4B942 is 1.15:1 and «ظهرًا» washed out in the 73651db3 widget
         * screenshots. Nile Night on the same pill is 6.50:1.
         */
        private val NEXT_TIME_MERIDIEM_COLOR = 0xFF123F46.toInt()
        /** The 4x3 rows: the next prayer in the app's brass, the ones that passed dimmed. */
        /** The default picture: the same Azhar night image the prayer card uses. */
        private val DEFAULT_BG = R.drawable.al_azhar_night
        private val NEXT_ROW_COLOR = 0xFFE8C36A.toInt()
        private val PAST_ROW_COLOR = 0xFF9FBDB4.toInt()
        private val ROW_COLOR = 0xFFE5EFE9.toInt()
        /** Shuruq is a time of day, not a prayer: always neutral, never the next-prayer gold. */
        private val EVENT_ROW_COLOR = 0xFFA9C6BD.toInt()
        private const val THIN_SPACE = "\u2009"

        /**
         * The header's place, as the approved design shows it: the city alone («القاهرة»), not the app's
         * «مصر · القاهرة». Only the Egypt prefix is dropped - a foreign label keeps its country, because
         * «السعودية · الرياض» is what tells a reader whose times these are.
         */
        private fun widgetPlace(raw: String): String {
            val place = raw.trim()
            for (prefix in listOf("مصر · ", "Egypt · ")) {
                if (place.startsWith(prefix)) {
                    val city = place.removePrefix(prefix).trim()
                    if (city.isNotEmpty()) return city
                }
            }
            return place
        }

        /**
         * The row's time with its meridiem set apart: bold, in the card's accent colour and behind a thin
         * space, at the row's own size. At 12sp «ص» and «م» are the same smudge, and the letter is the whole
         * difference between five in the morning and five in the evening, so weight and colour carry it.
         * It used to sit 1.15x larger than its digits too (Muse, 2026-12-19: «حجم واحد لاحقة الوقت»), which
         * left every row's suffix a different size from the next one's context and read as ragged. No view
         * is added, so a launcher that drops the spans still draws a correct row rather than a broken one.
         */
        private fun rowTimeText(time: String, meridiemColor: Int = MERIDIEM_COLOR): CharSequence {
            val parts = PrayerWidgetLogic.timeParts(time)
            if (parts.second.isEmpty()) return "\u200E${parts.first}"
            val text = SpannableString("\u200E${parts.first}$THIN_SPACE${parts.second}")
            val start = text.length - parts.second.length
            text.setSpan(StyleSpan(Typeface.BOLD), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(ForegroundColorSpan(meridiemColor), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return text
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, PrayerWidgetProvider::class.java))
            if (ids == null) return
            for (id in ids) render(context, manager, id)
        }

        /** Parses the stored snapshot. Anything unreadable is treated as no snapshot, never as a default. */
        fun parse(raw: String?): WidgetSnapshot {
            if (raw.isNullOrEmpty()) return WidgetSnapshot()
            val json = try {
                JSONObject(raw)
            } catch (error: Exception) {
                return WidgetSnapshot()
            }
            if (json.optInt("version", 0) != 1) return WidgetSnapshot()
            val dhikr = ArrayList<String>()
            val dhikrArray = json.optJSONArray("dhikr")
            if (dhikrArray != null) {
                for (index in 0 until dhikrArray.length()) {
                    val text = dhikrArray.optString(index, "").trim()
                    if (text.isNotEmpty()) dhikr.add(text)
                }
            }
            val days = ArrayList<WidgetDay>()
            val dayArray = json.optJSONArray("days")
            if (dayArray != null) {
                for (index in 0 until dayArray.length()) {
                    val day = dayArray.optJSONObject(index) ?: continue
                    val dateKey = day.optString("dateKey", "")
                    if (dateKey.length != 10) continue
                    days.add(
                        WidgetDay(
                            dateKey = dateKey,
                            hijri = day.optString("hijri", ""),
                            fajr = day.optString(KEY_FAJR, ""),
                            sunrise = day.optString(KEY_SUNRISE, ""),
                            dhuhr = day.optString(KEY_DHUHR, ""),
                            asr = day.optString(KEY_ASR, ""),
                            maghrib = day.optString(KEY_MAGHRIB, ""),
                            isha = day.optString(KEY_ISHA, "")
                        )
                    )
                }
            }
            return WidgetSnapshot(
                place = json.optString("place", ""),
                method = json.optString("method", ""),
                timezone = json.optString("timezone", ""),
                dhikr = dhikr,
                days = days,
                isDefaultPlace = json.optBoolean("placeIsDefault", false)
            )
        }

        /** The same provider adapts to the physical footprint, not presumed launcher grid labels. */
        enum class WidgetSize { TINY, ROW, COMPACT, DEFAULT, SMALL, TALL_COMPACT, TALL }

        private fun WidgetSize.isTall() = this == WidgetSize.TALL || this == WidgetSize.TALL_COMPACT
        private fun WidgetSize.isStrip() = this == WidgetSize.DEFAULT || this == WidgetSize.COMPACT

        // Confirmed launcher footprints: 287×249 is the six-time strip; 250×180 needs the compact six-row
        // layout; 250×110 is a compact strip, and 250×40 must fit a single horizontal line. A narrow and
        // relatively tall box below 280dp chooses stacked rows, even if its physical height is below 250dp.
        internal fun sizeOf(widthDp: Int, heightDp: Int): WidgetSize = when {
            widthDp <= 0 || heightDp <= 0 -> WidgetSize.TINY
            heightDp < 110 && widthDp < 250 -> WidgetSize.TINY
            heightDp < 110 -> WidgetSize.ROW
            widthDp < 250 -> WidgetSize.SMALL
            heightDp >= 250 -> WidgetSize.TALL
            widthDp < 280 && heightDp >= 160 -> WidgetSize.TALL_COMPACT
            heightDp < 145 -> WidgetSize.COMPACT
            else -> WidgetSize.DEFAULT
        }

        private fun placedSizeDp(context: Context, options: android.os.Bundle?) = widgetPlacedBounds(context, options)

        private fun layoutOf(size: WidgetSize): Int = when (size) {
            WidgetSize.TINY -> R.layout.rafeeq_widget_prayer_2x1
            WidgetSize.ROW -> R.layout.rafeeq_widget_prayer_4x1
            WidgetSize.COMPACT -> R.layout.rafeeq_widget_prayer_4x2_compact
            WidgetSize.DEFAULT -> R.layout.rafeeq_widget_prayer_4x2
            WidgetSize.SMALL -> R.layout.rafeeq_widget_prayer_2x2
            WidgetSize.TALL_COMPACT, WidgetSize.TALL -> R.layout.rafeeq_widget_prayer_4x3
        }

        // When the host sends only resize bounds these keys are the map it chooses from. The AOSP rule
        // (RemoteViews.fitsIn / findBestFitLayout, read 26 Dec) is: a key fits when ceil(widgetW)+1 > keyW and
        // ceil(widgetH)+1 > keyH - so a key EQUAL to the box does fit - and among the keys that fit the host
        // takes the nearest by squared distance, not the largest area; the smallest-area key is only the
        // fallback when none fit. The two 30dp keys that sat here were removed the same day: they were added on
        // a wrong "strictly inside" reading, and nothing can reach them anyway - WidgetLayoutPolicy.valid
        // refuses a height below 40 and the widget's own minResizeHeight is 60dp. 250x40 stays, as the debug
        // gallery's synthetic one-line target.
        private val fallbackBounds = listOf(
            WidgetBounds(110, 40), WidgetBounds(250, 40), WidgetBounds(110, 110),
            WidgetBounds(250, 110), WidgetBounds(250, 145), WidgetBounds(280, 145), WidgetBounds(250, 160), WidgetBounds(280, 220), WidgetBounds(250, 250),
        )

        private const val TALL_ROWS = 6
        private val TALL_ROW_IDS = intArrayOf(
            R.id.widget_row_0, R.id.widget_row_1, R.id.widget_row_2,
            R.id.widget_row_3, R.id.widget_row_4, R.id.widget_row_5
        )
        private val TALL_ROW_LABEL_IDS = intArrayOf(
            R.id.widget_row_label_0, R.id.widget_row_label_1, R.id.widget_row_label_2,
            R.id.widget_row_label_3, R.id.widget_row_label_4, R.id.widget_row_label_5
        )
        private val TALL_ROW_TIME_IDS = intArrayOf(
            R.id.widget_row_time_0, R.id.widget_row_time_1, R.id.widget_row_time_2,
            R.id.widget_row_time_3, R.id.widget_row_time_4, R.id.widget_row_time_5
        )
        private val STRIP_IDS = intArrayOf(
            R.id.widget_strip_0, R.id.widget_strip_1, R.id.widget_strip_2,
            R.id.widget_strip_3, R.id.widget_strip_4, R.id.widget_strip_5
        )
        private val STRIP_LABEL_IDS = intArrayOf(
            R.id.widget_strip_label_0, R.id.widget_strip_label_1, R.id.widget_strip_label_2,
            R.id.widget_strip_label_3, R.id.widget_strip_label_4, R.id.widget_strip_label_5
        )
        private val STRIP_TIME_IDS = intArrayOf(
            R.id.widget_strip_time_0, R.id.widget_strip_time_1, R.id.widget_strip_time_2,
            R.id.widget_strip_time_3, R.id.widget_strip_time_4, R.id.widget_strip_time_5
        )

        /**
         * The zone the clock and the midnight alarm draw in: the healed snapshot's own zone,
         * or the device's when the snapshot carries none or an id nobody knows - getTimeZone
         * answers GMT for an unknown id, and a GMT clock under a known city's name is a lie.
         */
        private fun zoneOf(snapshot: WidgetSnapshot): TimeZone {
            val zoneId = PrayerWidgetLogic.validZoneId(snapshot.timezone)
            return if (zoneId.isEmpty()) TimeZone.getDefault() else TimeZone.getTimeZone(zoneId)
        }

        /** «4:48 م» in the place's own zone, Western digits, no seconds. */
        private fun clockText(now: Long, zone: TimeZone): String {
            val format = SimpleDateFormat("h:mm", Locale.US)
            format.timeZone = zone
            val hour = SimpleDateFormat("H", Locale.US).apply { timeZone = zone }.format(Date(now)).toIntOrNull() ?: 0
            return ArabicDigits.of(format.format(Date(now))) + " " + if (hour < 12) WorshipChrome.tr("ص") else WorshipChrome.tr("م")
        }


        /**
         * The picture behind the rows. The dashboard decides it (preset or an upload) and the app
         * writes it here; with nothing written the widget uses the card's own default picture, so it
         * is never a blank panel. A pushed file is decoded small enough for RemoteViews' binder
         * limit, and a file that will not decode falls back to the default rather than a hole.
         */
        // The picture was decoded, cropped and scaled on every render, and the widget re-renders every minute
        // (review item, 25 Dec). One entry is enough: the key is the stored choice, and a pushed file's
        // lastModified is part of it so a re-upload is never served from the previous bytes.
        // One field, not two (main, 25 Dec - the third time this pattern came up tonight): the key and the bitmap
        // were separate volatiles written one after the other, so a reader on another thread could pair the new key
        // with the old picture and hand the widget the previous background.
        @Volatile private var bg: Pair<String, Bitmap?>? = null

        /** The selected picture itself (dashboard file, else the default preset), decoded small, remembered. */
        private fun backgroundBitmap(context: Context): Bitmap? {
            val raw = eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS)
                .getString(KEY_BG, "").orEmpty().trim()
            val file = if (raw.startsWith("file:")) raw.removePrefix("file:") else ""
            val key = raw + "|" + if (file.isEmpty()) "" else java.io.File(file).lastModified().toString()
            bg?.let { (cachedKey, bitmap) -> if (cachedKey == key) return bitmap }
            val decoded = decodeBackground(context, raw, file)
            bg = key to decoded
            return decoded
        }

        private fun decodeBackground(context: Context, raw: String, file: String): Bitmap? {
            val presetRes = PrayerCardBackground.presetDrawable(raw)
            if (presetRes != null) {
                return try {
                    // Sample 4 (1200px -> 300px): RemoteViews bitmaps cross a binder
                    // transaction; a 600px ARGB frame risks TransactionTooLargeException
                    // when several widgets update together.
                    BitmapFactory.decodeResource(context.resources, presetRes, BitmapFactory.Options().apply { inSampleSize = 4 })
                } catch (_: Exception) { null }
            }
            if (file.isNotEmpty()) {
                val bitmap = try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 480 || bounds.outHeight / sample > 480) sample *= 2
                    BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = sample })
                } catch (_: Exception) {
                    null
                }
                if (bitmap != null) return bitmap
            }
            return try {
                BitmapFactory.decodeResource(
                    context.resources, DEFAULT_BG,
                    BitmapFactory.Options().apply { inSampleSize = 4 }
                )
            } catch (_: Exception) {
                null
            }
        }

        /**
         * The preset pictures put the building/minaret on the left ~55% and
         * empty sky on the right; centerCrop on a squarish widget centred
         * the sky and pushed the building to the edge. Crop presets to the
         * building side first. A dashboard-uploaded file is never cropped:
         * its subject is unknown.
         *
         * 0.55, not 0.62 (Muse, 2026-12-19: «قصّ الأزهر يقطع المآذن»): the
         * crop decides the bitmap's shape, and centerCrop on the 4x3 only
         * crops the sides while the bitmap is narrower than the card. At
         * 0.62 of a 1200x498 preset the result is 1.49:1 against a 4x3 card's
         * ~1.33:1, so the launcher scaled it up and cut the top of the frame,
         * which is where the minarets are. 0.55 gives 1.32:1, so the full
         * height survives on every size.
         */
        private fun cropToBuilding(bitmap: Bitmap?): Bitmap? {
            if (bitmap == null || bitmap.width < 8) return bitmap
            val width = (bitmap.width * 0.55f).toInt().coerceIn(1, bitmap.width)
            return try {
                Bitmap.createBitmap(bitmap, 0, 0, width, bitmap.height)
            } catch (_: Exception) { bitmap }
        }

        /**
         * The widget's own ground: Nile Night into the brand teal, generated here so the widget never depends on a
         * picture and never looks like a photo frame on the home screen (Muse, 19 Dec).
         */
        private fun applyIdentityGradient(night: Boolean, views: RemoteViews, imageId: Int) {
            val gradient = Bitmap.createBitmap(2, 256, Bitmap.Config.ARGB_8888)
            val paint = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, 256f, if (night) 0xFF0B2B30.toInt() else 0xFFF7FBFA.toInt(), if (night) 0xFF123F46.toInt() else 0xFFF2F7F6.toInt(), Shader.TileMode.CLAMP)
            }
            Canvas(gradient).drawRect(0f, 0f, 2f, 256f, paint)
            views.setImageViewBitmap(imageId, gradient)
        }

        private fun applyBackground(context: Context, views: RemoteViews, imageId: Int, bitmap: Bitmap?) {
            if (bitmap != null) views.setImageViewBitmap(imageId, bitmap)
            else views.setImageViewResource(imageId, DEFAULT_BG)
        }

        /**
         * The 4x3 lower ground, generated from the selected picture itself (Ahmed, 16 Dec): the
         * sky tone sampled from the picture's empty upper corner, darkened for legibility, running
         * down into Nile Night. Changing the dashboard picture changes this gradient with it; it
         * is never a fixed panel and never plain green.
         */
        private fun applyTallGradient(night: Boolean, views: RemoteViews, source: Bitmap?) {
            var start = if (night) 0xFF101820.toInt() else 0xFFF7FBFA.toInt()
            if (source != null && source.width > 8 && source.height > 8) {
                var r = 0L; var g = 0L; var b = 0L; var count = 0L
                val x0 = (source.width * 0.70f).toInt(); val x1 = (source.width * 0.97f).toInt()
                val y0 = (source.height * 0.04f).toInt(); val y1 = (source.height * 0.26f).toInt()
                var y = y0
                while (y < y1) {
                    var x = x0
                    while (x < x1) {
                        val pixel = source.getPixel(x, y)
                        r += Color.red(pixel); g += Color.green(pixel); b += Color.blue(pixel); count++
                        x += 7
                    }
                    y += 7
                }
                if (count > 0) {
                    // Blend 80% toward the deep ground; even a white photo stays behind the caption contrast floor.
                    fun mix(channel: Long, deep: Int): Int =
                        (((channel / count) * 0.20) + deep * 0.80).toInt().coerceIn(0, 255)
                    start = if (night) Color.rgb(mix(r, 0x10), mix(g, 0x18), mix(b, 0x20)) else {
                        // A light photo-derived tint retains at least 96% of the light ground.
                        fun pale(channel: Long, ground: Int) = (((channel / count) * 0.04) + ground * 0.96).toInt()
                        Color.rgb(pale(r, 0xF7), pale(g, 0xFB), pale(b, 0xFA))
                    }
                }
            }
            val gradient = Bitmap.createBitmap(2, 256, Bitmap.Config.ARGB_8888)
            val paint = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, 256f, start, if (night) 0xFF123F46.toInt() else 0xFFF2F7F6.toInt(), Shader.TileMode.CLAMP)
            }
            Canvas(gradient).drawRect(0f, 0f, 2f, 256f, paint)
            views.setImageViewBitmap(R.id.widget_gradient_bg, gradient)
        }

        private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            applySavedLang(context)
            val prefs = eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS)
            // Heal a snapshot an older writer stored (blank place / Egypt place on a device
            // zone) before anything draws: clock, state and alarm all read the healed zone,
            // so a Cairo device never draws American time from a stale America/Los_Angeles.
            val snapshot = PrayerWidgetLogic.healed(
                parse(prefs.getStringOrNull(KEY_SNAPSHOT)), TimeZone.getDefault().id
            )
            val now = System.currentTimeMillis()
            val state = PrayerWidgetLogic.state(snapshot, now, TimeZone.getDefault().id)

            val options = manager.getAppWidgetOptions(widgetId)
            // Ahmed's decision (27 Dec): the widget draws the card by default, even when a picture is chosen for
            // the home prayer card; the dashboard opts the picture back in (WidgetBackgroundChoice).
            val pictureOnWidget = WidgetBackgroundChoice.showsPicture(
                prefs.getStringOrNull(KEY_BG), prefs.getStringOrNull(WidgetBackgroundChoice.KEY_ON_WIDGET)
            )
            val bgBitmap = if (pictureOnWidget) backgroundBitmap(context) else null
            val placed = placedSizeDp(context, options)
            val views = responsiveWidgetViews(placed, fallbackBounds, WidgetBounds(110, 40)) { bounds ->
                buildViews(context, sizeOf(bounds.widthDp, bounds.heightDp), bounds, snapshot, state, now, bgBitmap)
            }
            manager.updateAppWidget(widgetId, views)
            scheduleNext(context, snapshot, state, now)
        }

        /** One shape's RemoteViews, fully filled from the same snapshot and state. */
        private fun buildViews(
            context: Context,
            size: WidgetSize,
            bounds: WidgetBounds,
            snapshot: WidgetSnapshot,
            state: WidgetState,
            now: Long,
            bgBitmap: Bitmap?
        ): RemoteViews {
            if (size == WidgetSize.DEFAULT) {
                val place = when (state) {
                    WidgetState.NoPlace -> WorshipChrome.tr("رفيق · مواقيت الصلاة")
                    is WidgetState.NoTimes -> widgetPlace(state.place)
                    is WidgetState.Ready -> widgetPlace(state.place)
                }
                // bgBitmap already carries the choice: render() passes null unless the dashboard opted the
                // picture back in (WidgetBackgroundChoice).
                val userPhoto = bgBitmap
                val card = PrayerCard.build(context, bounds, state, now, place,
                    clockText(now, TimeZone.getDefault()), ramadanLabel().orEmpty(), userPhoto)
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?.putExtra("rafeeq_route", "worship")
                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    ?.let { card.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, REQUEST_REFRESH, it,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)) }
                return card
            }
            val fontScale = context.resources.configuration.fontScale
            val accessibleGrid = size == WidgetSize.DEFAULT && WidgetLayoutPolicy.prayerAccessibleGrid(bounds, fontScale)
            val accessibleCompact = size == WidgetSize.COMPACT && WidgetLayoutPolicy.prayerAccessibleCompact(bounds, fontScale)
            val views = RemoteViews(context.packageName, when {
                accessibleGrid -> R.layout.rafeeq_widget_prayer_4x2_accessible
                accessibleCompact -> R.layout.rafeeq_widget_prayer_4x2_compact_accessible
                else -> layoutOf(size)
            })
            val palette = WidgetPalette.of(context)
            palette.ink(views, R.color.widget_text_primary, R.id.widget_place, R.id.widget_clock)
            palette.ink(views, R.color.widget_text_secondary, R.id.widget_hijri)
            if (size != WidgetSize.SMALL) palette.ink(views, R.color.widget_text_secondary, R.id.widget_gregorian)
            palette.ink(views, if (size == WidgetSize.ROW || size == WidgetSize.TINY || size == WidgetSize.SMALL)
                R.color.widget_text_primary else R.color.widget_text_secondary, R.id.widget_next_label)
            palette.ink(views, R.color.widget_capsule_text, R.id.widget_next_time)
            palette.ink(views, if (size == WidgetSize.SMALL) R.color.widget_text_secondary else R.color.widget_accent,
                R.id.widget_countdown, R.id.widget_countdown_tick)
            palette.ink(views, R.color.widget_accent, R.id.widget_note)
            palette.progress(views, R.id.widget_progress)
            views.setInt(R.id.widget_root, "setLayoutDirection", widgetLayoutDirection())
            val largeText = fontScale >= 1.5f
            // At double text the compact card keeps its six times and its counter and drops the date line
            // instead (main, 29 Dec 2026: drop decoration before information). Below that it keeps the
            // behaviour it shipped with.
            val compactKeepsTimes = size == WidgetSize.COMPACT && WidgetLayoutPolicy.prayerCompactKeepsTimes(bounds, fontScale)
            val omitCompactStrip = size == WidgetSize.COMPACT && fontScale >= 1.3f && !compactKeepsTimes
            // The brand badge is decoration too: at double text the place line needs the room the badge held,
            // and a badge drawn over «افتراضي» is worse than no badge (250x144 at font 2.0).
            if (accessibleCompact && compactKeepsTimes) views.setViewVisibility(R.id.widget_logo, View.GONE)

            // The clock is the user's own wall clock (device zone), matching the
            // status bar; prayer times keep the place's zone. A Cairo widget on a
            // UTC device read 2:12 under a 12:12 status bar (Instinct screenshot).
            views.setTextViewText(R.id.widget_clock, rowTimeText(clockText(now, TimeZone.getDefault()), palette.color(R.color.widget_text_secondary)))
            // Measured strip and tall cards retain both dates. The 40dp row has only one prayer line.
            val headerClock = size.isStrip() && !accessibleCompact
            views.setViewVisibility(R.id.widget_clock, if (headerClock) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_gregorian, View.GONE)
            // Default stays the approved brand gradient. An explicit dashboard picture is shared
            // with the home card; text remains behind the dark widget scrim/gradient.
            if (size.isTall()) {
                views.setInt(R.id.widget_root, "setBackgroundResource", palette.prayerScrim)
                views.setViewVisibility(R.id.widget_gradient_bg, if (palette.amoled) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_hero, if (palette.amoled || largeText || size == WidgetSize.TALL_COMPACT) View.GONE else View.VISIBLE)
                if (!palette.amoled) {
                    applyBackground(context, views, R.id.widget_hero, bgBitmap)
                    if (bgBitmap != null) applyTallGradient(palette.dark, views, bgBitmap)
                    else applyIdentityGradient(palette.dark, views, R.id.widget_gradient_bg)
                }
            } else if (palette.amoled) {
                views.setViewVisibility(R.id.widget_bg, View.GONE)
                views.setInt(R.id.widget_content, "setBackgroundResource", palette.prayerScrim)
            } else if (bgBitmap != null) {
                views.setViewVisibility(R.id.widget_bg, View.VISIBLE)
                val stored = PrayerCardBackground.stored(context)
                val isKnownDarkPreset = stored == "preset:al-azhar-night"
                val narrow = size == WidgetSize.TINY || size == WidgetSize.SMALL
                val photo = if (isKnownDarkPreset && narrow) cropToBuilding(bgBitmap) else bgBitmap
                views.setInt(R.id.widget_content, "setBackgroundResource",
                    if (!palette.dark) palette.prayerScrim
                    else if (isKnownDarkPreset) R.drawable.rafeeq_widget_photo_scrim_night else R.drawable.rafeeq_widget_photo_scrim)
                applyBackground(context, views, R.id.widget_bg, photo)
            } else {
                views.setViewVisibility(R.id.widget_bg, View.VISIBLE)
                views.setInt(R.id.widget_content, "setBackgroundResource", palette.prayerScrim)
                applyIdentityGradient(palette.dark, views, R.id.widget_bg)
            }

            when (state) {
                WidgetState.NoPlace -> {
                    views.setTextViewText(R.id.widget_place, WorshipChrome.tr("رفيق · مواقيت الصلاة"))
                    views.setTextViewText(R.id.widget_next_label, WorshipChrome.tr("افتح رفيق لتحديث المواقيت"))
                    views.setViewVisibility(R.id.widget_next_time, View.GONE)
                    views.setViewVisibility(R.id.widget_countdown, View.GONE)
                    views.setViewVisibility(R.id.widget_countdown_tick, View.GONE)
                    views.setViewVisibility(R.id.widget_progress, View.GONE)
                    views.setViewVisibility(R.id.widget_note, View.GONE)
                    hideSecondary(views, size)
                }
                is WidgetState.NoTimes -> {
                    views.setTextViewText(R.id.widget_place, widgetPlace(state.place))
                    views.setTextViewText(R.id.widget_next_label, WorshipChrome.tr("افتح رفيق لتحديث المواقيت"))
                    views.setViewVisibility(R.id.widget_next_time, View.GONE)
                    views.setViewVisibility(R.id.widget_countdown, View.GONE)
                    views.setViewVisibility(R.id.widget_countdown_tick, View.GONE)
                    views.setViewVisibility(R.id.widget_progress, View.GONE)
                    views.setViewVisibility(R.id.widget_note, View.GONE)
                    hideSecondary(views, size)
                }
                is WidgetState.Ready -> {
                    val nextLabel = if (state.nextIsTomorrow) WorshipChrome.tr("{label} بكرة", mapOf("label" to (state.nextLabel))) else state.nextLabel
                    views.setTextViewText(R.id.widget_place, widgetPlace(state.place))
                    views.setTextViewText(
                        R.id.widget_next_label,
                        if (size == WidgetSize.ROW || (accessibleCompact && !compactKeepsTimes)) nextLabel else WorshipChrome.tr("باقي على {label}", mapOf("label" to nextLabel))
                    )
                    // The approved 4x2 carries the next prayer twice on purpose: the hero's label beside the
                    // countdown and the gold capsule. Hiding the capsule on DEFAULT because the strip repeats
                    // that time dropped an element the design draws, so it stays - the design is the spec.
                    views.setViewVisibility(R.id.widget_next_time, View.VISIBLE)
                    views.setTextViewText(R.id.widget_next_time, rowTimeText(state.nextTime, palette.color(R.color.widget_capsule_text)))
                    // Reserve separate date boxes on both wider layouts, never a long concatenated label.
                    if (size.isTall()) {
                        renderRows(palette, views, state, TALL_ROW_IDS, TALL_ROW_LABEL_IDS, TALL_ROW_TIME_IDS)
                        if (largeText) TALL_ROW_IDS.forEach { views.setViewVisibility(it, View.GONE) }
                    } else {
                        if (size.isStrip()) {
                            renderRows(palette, views, state, STRIP_IDS, STRIP_LABEL_IDS, STRIP_TIME_IDS)
                            if (((largeText && !accessibleGrid) && !compactKeepsTimes) || omitCompactStrip) STRIP_IDS.forEach { views.setViewVisibility(it, View.GONE) }
                            // largeText hid the strip on every non-grid card, which is the other half of why the
                            // 250x144 frame at font 2.0 showed no times (run 52435740855: only widget_countdown,
                            // widget_next_label, widget_next_time and widget_place reached the log). The compact
                            // card that keeps its times must keep its strip too.
                            views.setViewVisibility(R.id.widget_strip_group, if (((largeText && !accessibleGrid) && !compactKeepsTimes) || omitCompactStrip) View.GONE else View.VISIBLE)
                        }
                        // The small card is ~150dp wide: «فاضل 52 يوم على رمضان ·
                        // 9 رجب 1448» ellipsised there. It carries the Ramadan
                        // countdown alone in season, the Hijri date alone out of
                        // it - never a truncated line (Ahmed, 2026-12-18).
                        val dateLine = when (size) {
                            WidgetSize.SMALL -> ramadanLabel() ?: state.hijri
                            WidgetSize.COMPACT, WidgetSize.DEFAULT -> state.hijri
                            WidgetSize.ROW -> ""
                            else -> hijriWithRamadan(state.hijri)
                        }
                        // The smallest card keeps the prayer, its time and the progress line; the Hijri date is
                        // the one line it can afford to lose once the text is enlarged.
                        val dateStandsDown = WidgetLayoutPolicy.prayerSmallDropsDate(bounds, fontScale)
                        views.setViewVisibility(R.id.widget_hijri, if (dateLine.isEmpty() || dateStandsDown || compactKeepsTimes) View.GONE else View.VISIBLE)
                        views.setTextViewText(R.id.widget_hijri, dateLine)
                    }
                    if (size.isStrip() || size.isTall()) {
                        views.setTextViewText(R.id.widget_gregorian, state.gregorian)
                        views.setViewVisibility(R.id.widget_gregorian,
                            if (state.gregorian.isBlank() || compactKeepsTimes) View.GONE else View.VISIBLE)
                    }
                    val remaining = state.nextAtMillis - now
                    // One label, never a Chronometer. Android's count-down Chronometer prefixes the
                    // remaining time with a minus, so the widget read «- 59:14» in the last hour (Ahmed's
                    // video, 19 Dec) — a countdown that looks like a negative number. The Chronometer was
                    // there to avoid a wake-up a minute, but the alarm below already fires on
                    // PrayerCountdown.nextMinuteBoundary for this very label, so the ticking cost nothing
                    // to begin with.
                    // The hero is the big HH:MM:SS counter the approved design asks for. A Chronometer
                    // ticks inside the launcher on its own, so the seconds move with no wake-up from the
                    // app: the base is the prayer moment on the elapsedRealtime clock and countDown makes
                    // it run towards it. Below one minute the text label takes over — a Chronometer that
                    // has passed its base counts into negatives («- 00:05»), which is the bug Ahmed saw.
                    // A delayed inexact alarm can leave Chronometer running below zero. The
                    // static minute-granularity label is truthful until the next scheduled refresh.
                    // A Chronometer cannot autosize, so at a large font scale it would clip the hero: the text
                    // label takes over there and shrinks into the box instead (Ahmed's rule: no text is cut at
                    // any font size).
                    // Ahmed's voice note (29 Dec 2026): the countdown on the launcher ticks in seconds, not
                    // «3 ساعات و20 دقيقة». The Chronometer is native to the launcher — no app refresh, so the
                    // ~30-minute widget update limit never touches it — and it cannot autosize, so an enlarged
                    // font keeps the minute label. That fallback is the documented exception, not the rule.
                    val heroTicks = remaining > 60_000L && !largeText && !accessibleGrid
                    views.setViewVisibility(R.id.widget_countdown_tick, if (heroTicks) View.VISIBLE else View.GONE)
                    // The smallest card (under 250dp wide) at enlarged text stands the countdown down so the
                    // prayer time stays on screen (Ahmed, 27 Dec: the time wins over the counter). The policy was
                    // written and tested for this on 27 Dec but never called from here, so a 110x110 card at
                    // font 2.0 still wrapped «بعد 1 س 36 د» into three lines inside a two-line box and clipped the
                    // third (wmat-prayer-light-110x110-f2.0, run 52425874477: internalClip=true, textEnd 12/12)
                    // while the time capsule left the frame entirely.
                    val countdownStandsDown = heroTicks ||
                        WidgetLayoutPolicy.prayerTimeOnly(bounds, fontScale) ||
                        WidgetLayoutPolicy.prayerSmallTimeOnly(bounds, fontScale)
                    views.setViewVisibility(R.id.widget_countdown, if (countdownStandsDown) View.GONE else View.VISIBLE)
                    if (heroTicks) {
                        // A Chronometer counts inside the launcher with no wake-up from the app, so the seconds
                        // move: base is the prayer moment on the elapsedRealtime clock, and countDown makes it
                        // run towards it. It is hidden below a minute because a late alarm would let it pass its
                        // base and read «- 00:05», which is the bug Ahmed saw on 19 Dec.
                        views.setChronometer(
                            R.id.widget_countdown_tick,
                            SystemClock.elapsedRealtime() + remaining,
                            null,
                            true
                        )
                        views.setChronometerCountDown(R.id.widget_countdown_tick, true)
                    } else {
                        views.setTextViewText(R.id.widget_countdown, if (size == WidgetSize.ROW || size.isStrip() || size.isTall()) PrayerCountdown.numericLabel(remaining) else PrayerCountdown.label(remaining))
                    }
                    val fraction = PrayerWidgetLogic.progressFraction(state.previousAtMillis, state.nextAtMillis, now)
                    views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
                    views.setProgressBar(R.id.widget_progress, 1000, (fraction * 1000f).toInt(), false)
                    if (state.polar) {
                        views.setViewVisibility(R.id.widget_note, View.VISIBLE)
                        views.setTextViewText(R.id.widget_note, WorshipChrome.tr("الشمس مش بتشرق ولا بتغيب النهارده"))
                    } else {
                        val seasonal = if (size == WidgetSize.DEFAULT || size == WidgetSize.TALL) ramadanLabel().orEmpty() else ""
                        views.setTextViewText(R.id.widget_note, seasonal)
                        views.setViewVisibility(R.id.widget_note, if (seasonal.isBlank()) View.GONE else View.VISIBLE)
                    }
                    if (size.isTall()) {
                        val dateLine = state.hijri
                        views.setViewVisibility(R.id.widget_hijri, if (dateLine.isBlank()) View.GONE else View.VISIBLE)
                        views.setTextViewText(R.id.widget_hijri, dateLine)
                    }
                }
            }

            // The smallest widget cannot hold a complete ticker and date without cutting the prayer time.
            // A full spoken description remains available, and tapping opens the complete prayer screen.
            if (size == WidgetSize.ROW) {
                views.setViewVisibility(R.id.widget_place, View.GONE)
                views.setViewVisibility(R.id.widget_hijri, View.GONE)
                views.setViewVisibility(R.id.widget_gregorian, View.GONE)
                views.setViewVisibility(R.id.widget_progress, View.GONE)
                views.setViewVisibility(R.id.widget_note, View.GONE)
            }
            if (size == WidgetSize.TINY) {
                views.setViewVisibility(R.id.widget_place, View.GONE)
                views.setViewVisibility(R.id.widget_hijri, View.GONE)
                views.setViewVisibility(R.id.widget_countdown, View.GONE)
                views.setViewVisibility(R.id.widget_progress, View.GONE)
                views.setViewVisibility(R.id.widget_note, View.GONE)
            }
            if (size == WidgetSize.SMALL && largeText) {
                views.setViewVisibility(R.id.widget_hijri, View.GONE)
                // The capsule fills the card at 2x (wmat-prayer-light-110x110-f2.0, run 52542391511): the progress
                // line had nowhere left to sit and peeked out under it as a loose bar. Progress is decoration, the
                // time is information — the decoration goes.
                views.setViewVisibility(R.id.widget_progress, View.GONE)
            }
            val summary = when (state) {
                WidgetState.NoPlace -> WorshipChrome.tr("افتح رفيق لتحديث المواقيت")
                is WidgetState.NoTimes -> state.place + " · " + WorshipChrome.tr("افتح رفيق لتحديث المواقيت")
                is WidgetState.Ready -> listOf(
                    state.place,
                    if (state.nextIsTomorrow) WorshipChrome.tr("{label} بكرة", mapOf("label" to state.nextLabel)) else state.nextLabel,
                    state.nextTime, PrayerCountdown.label(state.nextAtMillis - now),
                    state.hijri, state.gregorian, ramadanLabel().orEmpty(),
                    if (state.polar) WorshipChrome.tr("الشمس مش بتشرق ولا بتغيب النهارده") else "",
                    if (size.isStrip() || size.isTall()) state.allRows.joinToString(" · ") { "${it.label} ${it.time}" } else ""
                ).filter { it.isNotBlank() }.joinToString(" · ")
            }
            views.setContentDescription(R.id.widget_root, summary)

            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.putExtra("rafeeq_route", "worship")
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (launch != null) {
                val tap = PendingIntent.getActivity(
                    context, REQUEST_REFRESH, launch,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, tap)
            }
            return views
        }

        /**
         * The six times - Fajr, Shuruq, Dhuhr, Asr, Maghrib, Isha - as full rows
         * on the 4x3 and as a compact six-column strip on the 4x2: past ones
         * dimmed, the next one in gold, Shuruq always the neutral event colour,
         * never the next prayer and never gold.
         */
        private fun renderRows(
            palette: WidgetPalette,
            views: RemoteViews,
            state: WidgetState.Ready,
            rowIds: IntArray,
            labelIds: IntArray,
            timeIds: IntArray
        ) {
            for (index in 0 until TALL_ROWS) {
                val row = state.allRows.getOrNull(index)
                if (row == null) {
                    views.setViewVisibility(rowIds[index], View.GONE)
                    continue
                }
                views.setViewVisibility(rowIds[index], View.VISIBLE)
                // Label at the start edge (right in Arabic), time at the end edge: the row
                // spans the widget instead of cramming «label · time» into the right third
                // with the left side empty (Ahmed 2026-12-17).
                views.setTextViewText(labelIds[index], row.label)
                val color = palette.color(when {
                    row.isEvent || row.isPast -> R.color.widget_text_secondary
                    row.isNext -> R.color.widget_accent
                    else -> R.color.widget_strip_text
                })
                // Digits only in the six-time strip (Claude, 27 Dec 2026): at 250dp every column is ~39dp and
                // «5:17 ص» + «6:50 ص» ran together («ص6:50 ص 5:17» in the 250x110 frame). The 4x2 strip never
                // carried the meridiem either, so this is the small cards joining it - the capsule above keeps
                // its «5:03 م», which is where the meridiem still has room to be read.
                views.setTextViewText(timeIds[index], PrayerWidgetLogic.timeParts(row.time).first)
                views.setTextColor(labelIds[index], color)
                views.setTextColor(timeIds[index], color)
            }
        }

        /**
         * Ramadan run-up beside the Hijri date (Ahmed, 2026-12-18). Egypt's
         * date, like the prayer card — Dar al-Ifta's announcement is an
         * Egypt date, so a device in another zone must not flip the count
         * a day early or late. The countdown comes first: the hijri line
         * ellipsises at its end on the small layouts, and the tail it may
         * lose is the date, never the reminder.
         */
        private fun ramadanLabel(): String? = RamadanCountdown.labelFor(
            java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")),
            Strings.lang == "en",
        )

        private fun hijriWithRamadan(hijri: String): String {
            val ramadan = ramadanLabel() ?: return hijri
            return if (hijri.isEmpty()) ramadan else "$ramadan · $hijri"
        }

        private fun hideSecondary(views: RemoteViews, size: WidgetSize) {
            if (size.isTall()) {
                for (id in TALL_ROW_IDS) views.setViewVisibility(id, View.GONE)
            }
            if (size.isStrip()) {
                for (id in STRIP_IDS) views.setViewVisibility(id, View.GONE)
            }
            views.setViewVisibility(R.id.widget_hijri, View.GONE)
            if (size != WidgetSize.SMALL) views.setViewVisibility(R.id.widget_gregorian, View.GONE)
        }

        /**
         * One alarm: next minute boundary (countdown label), next prayer, or next local midnight
         * in the place's own zone, whichever is first.
         */
        private fun scheduleNext(context: Context, snapshot: WidgetSnapshot, state: WidgetState, now: Long) {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, PrayerWidgetProvider::class.java).setAction(ACTION_REFRESH)
            val pending = PendingIntent.getBroadcast(
                context, REQUEST_REFRESH, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val midnight = nextMidnight(zoneOf(snapshot), now)
            val at = when (state) {
                // Minute boundary: the static countdown label changes once a minute.
                is WidgetState.Ready -> minOf(
                    state.nextAtMillis + 1_000L,
                    midnight,
                    PrayerCountdown.nextMinuteBoundary(now)
                )
                else -> minOf(now + STALE_RECHECK_MILLIS, midnight)
            }
            // قرار واحد لكل المنبهات (مراجعة ٢١ ديسمبر): الويدجت كان بيعيد منطق Exact/inexact بإيده،
            // فأحيانًا كان بيحط منبه غير دقيق بينما الأذان نفسه دقيق. AlarmPlan هو المصدر الوحيد.
            eg.rafeeq.app.core.AlarmPlan.set(context, at, pending)
        }

        private fun nextMidnight(zone: TimeZone, now: Long): Long {
            val calendar = Calendar.getInstance(zone, Locale.US)
            calendar.timeInMillis = now
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 2)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.add(Calendar.DAY_OF_MONTH, 1)
            return calendar.timeInMillis
        }
    }
}
