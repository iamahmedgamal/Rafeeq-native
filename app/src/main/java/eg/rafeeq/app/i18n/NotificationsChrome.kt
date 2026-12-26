package eg.rafeeq.app.i18n

import android.content.Context
import eg.rafeeq.app.storage.PrefsStore

/**
 * Notification chrome English dictionary (Ahmed, 19 Dec 2026): every word a notification puts on the phone —
 * title, body, channel name and description, and the action buttons — in the language the device is set to.
 *
 * Keyed by the Arabic source string, like the other chrome dictionaries: the Arabic in the code stays the key, and
 * a string with no entry here stays visibly Arabic rather than turning into an internal id on screen. Where a
 * screen already says the same thing (a channel name, the word for the adhan, the sleep-adhkar body), the English
 * here is that screen's own wording, so the notification and the screen do not drift apart.
 *
 * Notifications are posted from receivers and services that run without MainActivity, so in a fresh process
 * nothing has loaded `rfq_lang` into [Strings.lang]. [trIn] reads the stored language first; use it from every
 * entry point that is not a composable.
 */
object NotificationsChrome {
    val en: Map<String, String> = mapOf(
        // The adhan row while a recording plays, and the dua after it.
        "الأذان" to "Adhan",
        "دعاء بعد الأذان" to "Dua after the adhan",
        "إيقاف" to "Stop",

        // Smart templates whose English the worship chrome does not carry yet (the rest already does).
        "اقرأ أذكار النوم، وتوضأ قبل ما تنام." to "Read the sleep adhkar, and make wudu before you sleep.",
        "الصلاة على النبي ﷺ يوم الجمعة" to "Blessings on the Prophet ﷺ on Friday",
        "أكثِر من الصلاة على النبي ﷺ والدعاء." to "Send more blessings on the Prophet ﷺ and make dua.",

        // A reminder the person set on a service.
        "تذكير بخدمة حكومية" to "Government service reminder",
        "{name} — راجع الأوراق والخطوات المطلوبة." to "{name} — check the required papers and steps.",

        // Train channels, the ongoing tracking row, and the trip notifications.
        "تغييرات القطارات" to "Train changes",
        "تذكير الرحلات" to "Trip reminders",
        "تتبّع الرحلات" to "Trip tracking",
        "تتبّع الرحلة" to "Live trip",
        "تنبيهات اقتراب المحطات أثناء رحلة قطار تتتبعها" to "Station-approach alerts during a train trip you are tracking",
        "تتبّع رحلة القطار" to "Train trip tracking",
        "مشاركة رحلة القطار" to "Train rider sharing",
        "بتشارك آخر محطة للقطار {number}" to "Sharing the last stop of train {number}",
        "المشاركة شغالة بإذنك — تقدر توقفها دلوقتي." to "Sharing is active with your consent — you can stop now.",
        "إيقاف المشاركة" to "Stop sharing",
        "إيقاف التتبّع" to "Stop tracking",
        "جارٍ تتبّع القطار {number}…" to "Tracking train {number}…",
        "الرحلة شغالة — بانتظار المحطة التالية" to "Trip in progress — waiting for the next station",
        "المحطة التالية: {station}" to "Next station: {station}",
        "المحطة التالية: {station} — {distance} م" to "Next station: {station} — {distance} m",
        "المحطة التالية: {station} — بعد {eta} دقيقة" to "Next station: {station} — in {eta} min",
        "المحطة" to "Station",
        "تغيّر في قطارك" to "Your train changed",
        "قطار {number} بعد {minutes} دقيقة" to "Train {number} in {minutes} min",
        "{from} ← {to} — جهّز نفسك للسفر." to "{from} → {to} — get ready to travel.",
        "ملخص رحلات الأسبوع" to "Weekly trip summary",
        "وصلت {station}" to "Arrived at {station}",
        "وصلت {destination} — انتهت الرحلة" to "Arrived at {destination} — trip ended",
        "وصلت بالسلامة." to "You've arrived safely.",
        "قربت توصل للمحطة التالية" to "Approaching the next station",
        "باقي {distance}" to "{distance} to go",
        " · بعد {eta} د" to " · in {eta} min",
        "{metres} م" to "{metres} m",
        "{km} كم" to "{km} km",
        "رحلة واحدة الأسبوع ده" to "1 trip this week",
        "رحلتين الأسبوع ده" to "2 trips this week",
        "{n} رحلات الأسبوع ده" to "{n} trips this week",
        "{n} رحلة الأسبوع ده" to "{n} trips this week",
        " — أكثر خط: {route}" to " — most-used line: {route}",

        // The expenses widget, which draws its own text with no screen around it.
        "مصروفاتك" to "Your expenses",
        "افتح رفيق عشان تبدأ" to "Open Rafeeq to get started",
        "تعذر قراءة المصروفات" to "Couldn't read your expenses",
    )

    /** Arabic source in, display text out: English only when the chosen language is English. */
    fun tr(ar: String, values: Map<String, Any?> = emptyMap()): String {
        var out = if (Strings.lang == "en") en[ar] ?: ar else ar
        for ((key, value) in values) out = out.replace("{$key}", value.toString())
        return out
    }

    /**
     * [tr] for a receiver or a service: the language is read from the store first, because a process started by
     * an alarm, a reboot or a location update has not loaded it.
     */
    fun trIn(context: Context, ar: String, values: Map<String, Any?> = emptyMap()): String {
        syncLang(context)
        return tr(ar, values)
    }

    /** Loads the stored language into [Strings.lang]. Safe to call from any thread. */
    fun syncLang(context: Context) {
        Strings.lang = PrefsStore(context.applicationContext).get("rfq_lang")
            ?.takeIf { it == "en" || it == "ar" } ?: "ar"
    }
}
