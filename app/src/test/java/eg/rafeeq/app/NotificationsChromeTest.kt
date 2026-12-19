package eg.rafeeq.app

import eg.rafeeq.app.i18n.NotificationsChrome
import eg.rafeeq.app.i18n.Strings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Every word a notification puts on the phone has an English line, and the Arabic is unchanged.
 *
 * The list is the notification surface itself — the adhan row, the smart templates whose English the worship chrome
 * did not carry, the service reminder, the train channels and trip notifications, and the expenses widget. A string
 * that loses its entry here does not fail loudly on the phone: it just stays Arabic for an English reader, which is
 * what this test is for.
 */
class NotificationsChromeTest {

    private val surface = listOf(
        "الأذان", "دعاء بعد الأذان", "إيقاف",
        "اقرأ أذكار النوم، وتوضأ قبل ما تنام.", "الصلاة على النبي ﷺ يوم الجمعة", "أكثِر من الصلاة على النبي ﷺ والدعاء.",
        "تذكير بخدمة حكومية", "{name} — راجع الأوراق والخطوات المطلوبة.",
        "تغييرات القطارات", "تذكير الرحلات", "تتبّع الرحلات", "تتبّع الرحلة",
        "تنبيهات اقتراب المحطات أثناء رحلة قطار تتتبعها", "تتبّع رحلة القطار", "إيقاف التتبّع",
        "جارٍ تتبّع القطار {number}…", "الرحلة شغالة — بانتظار المحطة التالية",
        "المحطة التالية: {station}", "المحطة التالية: {station} — {distance} م",
        "المحطة التالية: {station} — بعد {eta} دقيقة", "المحطة",
        "تغيّر في قطارك", "قطار {number} بعد {minutes} دقيقة", "{from} ← {to} — جهّز نفسك للسفر.",
        "ملخص رحلات الأسبوع", "وصلت {station}", "وصلت {destination} — انتهت الرحلة", "وصلت بالسلامة.",
        "قربت توصل للمحطة التالية", "باقي {distance}", " · بعد {eta} د", "{metres} م", "{km} كم",
        "رحلة واحدة هذا الأسبوع", "رحلتين هذا الأسبوع", "{n} رحلات هذا الأسبوع", "{n} رحلة هذا الأسبوع",
        " — أكثر خط: {route}",
        "مصروفاتك", "افتح رفيق عشان تبدأ", "تعذر قراءة المصروفات",
    )

    @After
    fun restoreArabic() {
        Strings.lang = "ar"
    }

    @Test
    fun everyNotificationStringHasAnEnglishLine() {
        val missing = surface.filter { NotificationsChrome.en[it].isNullOrBlank() }
        assertEquals("notification strings with no English: $missing", emptyList<String>(), missing)
    }

    @Test
    fun englishFillsThePlaceholdersAndArabicStaysArabic() {
        Strings.lang = "en"
        assertEquals("Tracking train 12…", NotificationsChrome.tr("جارٍ تتبّع القطار {number}…", mapOf("number" to "12")))
        Strings.lang = "ar"
        assertEquals("جارٍ تتبّع القطار 12…", NotificationsChrome.tr("جارٍ تتبّع القطار {number}…", mapOf("number" to "12")))
    }
}
