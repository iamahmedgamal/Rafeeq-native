package eg.rafeeq.app

import eg.rafeeq.app.notif.PrayerScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The adhan notification's title is his sentence, and it stays his sentence.
 *
 * Two rounds of this already went wrong in the same way: the alert once carried only the prayer's name, and then it
 * carried «حان الآن موعد صلاة الظهر», which is our paraphrase of what he asked for rather than what he asked for. He
 * said «حان الآن موعد أذان الفجر، حان الآن موعد أذان الظهر» (voice note, 7 Dec), and the web repo pins that phrasing
 * with tests/adhanWordingIsHisPhrase.test.mjs, which rejects «حان الآن وقت صلاة».
 *
 * So the title is asserted here rather than left to whoever edits the scheduler next: a string nobody tests is a
 * string that changes back.
 */
class AdhanTitleTest {

    @Test
    fun theTitleIsHisSentenceWithThePrayerNamed() {
        assertEquals("حان الآن موعد أذان الظهر", PrayerScheduler.adhanTitle("الظهر"))
        assertEquals("حان الآن موعد أذان الفجر", PrayerScheduler.adhanTitle("الفجر"))
    }

    @Test
    fun withoutAPrayerItStillSaysTheAdhanAndNamesNobody() {
        assertEquals("حان الآن موعد الصلاة", PrayerScheduler.adhanTitle(null))
        assertEquals("حان الآن موعد الصلاة", PrayerScheduler.adhanTitle(""))
    }

    @Test
    fun noTitleThisAppBuildsUsesThePhraseTheWebTestRejects() {
        for (title in listOf(PrayerScheduler.adhanTitle("الظهر"), PrayerScheduler.adhanTitle(null))) {
            assertFalse("«وقت صلاة» is rejected by tests/adhanWordingIsHisPhrase.test.mjs: $title", title.contains("وقت صلاة"))
        }
    }

    @Test
    fun aNamedTitleIsNeverTheBareParaphrase() {
        // «موعد صلاة الظهر» was what shipped before this test existed: the words are right, the sentence is not his.
        assertFalse(PrayerScheduler.adhanTitle("الظهر").contains("موعد صلاة"))
    }

    @Test
    fun aPrayerKeyResolvesToItsNameAndAnUnknownKeyToNothing() {
        assertEquals("الظهر", PrayerScheduler.prayerLabel("Dhuhr"))
        assertEquals("الفجر", PrayerScheduler.prayerLabel("Fajr"))
        assertNull(PrayerScheduler.prayerLabel("nonsense"))
        assertNull(PrayerScheduler.prayerLabel(null))
    }
}
