package eg.rafeeq.app

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.profile.ProfileStaticCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home + profile dictionary wired at call sites: complete, clean English, same count as web mirror. */
class HomeProfileChromeTest {

    /**
     * Keys retired on purpose, with the reason, so the reference list keeps its full history while the gate keeps
     * its teeth: any OTHER key that disappears is still red (main, 25 Dec).
     *
     * - «اضغط الرقم للاتصال»: the emergency screen and its section guide carried the same instruction in two
     *   wordings. The screen's own sentence («اضغط على الرقم للاتصال على طول.») is the one kept, the guide now says
     *   it too, and this key has no reader left.
     */
    private val retiredKeys = setOf(
        "اضغط الرقم للاتصال",
        // 30 Dec 2026: the vault paragraph now names the security answer and says Google recovery is opt-in.
        "الخزنة بتتحفظ على جهازك. مستندات الخزنة لا تُرفع لخوادمنا إلا لو فعّلت بنفسك النسخة السحابية المشفّرة (اختيارية ومقفولة افتراضيًا)، وتُشفّر على الجهاز عند تفعيل قفلها. لو نسيت الرقم السري، تقدر ترجّعها بحساب جوجل اللي داخل بيه: رفيق بيحفظ نسخة مشفّرة من مفتاح الخزنة في إعدادات حسابك، وبتحتاج تكون داخل بنفس الحساب عشان تختار رقم جديد. ومفيش نسخة منها في النسخة الاحتياطية التلقائية بتاعة جوجل؛ النسخة الاحتياطية المشفرة على درايف بتتعمل بس لو طلبتها بنفسك من الخزنة.",
        "الخزنة بتتحفظ على جهازك. مستندات الخزنة لا تُرفع لخوادمنا، وتُشفّر على الجهاز عند تفعيل قفلها. لو نسيت الرقم السري، تقدر ترجّعها بحساب جوجل اللي داخل بيه: رفيق بيحفظ نسخة مشفّرة من مفتاح الخزنة في إعدادات حسابك، وبتحتاج تكون داخل بنفس الحساب عشان تختار رقم جديد. ومفيش نسخة منها في النسخة الاحتياطية التلقائية بتاعة جوجل؛ النسخة الاحتياطية المشفرة على درايف بتتعمل بس لو طلبتها بنفسك من الخزنة.",
    )

    @Test fun dictionaryIsCompleteAndClean() {
        // A COUNT CANNOT CATCH A LOST KEY (review, 19 Dec): with «size >= 739» the dictionary could lose 13 entries
        // and the suite stayed green, because new keys paid for the lost ones. The reference list below is the set of
        // keys this dictionary is expected to carry; every one of them must still be there. A key ADDED later is
        // free, a key that DISAPPEARS is red — which is the failure this test exists for.
        // A JSON array, not one key per line: a key can carry a real newline, and a line-per-key file split those in
        // half and then reported them missing.
        val reference = org.json.JSONArray(
            javaClass.classLoader!!.getResourceAsStream("i18n/homeprofile-keys.txt")!!
                .bufferedReader().readText()
        ).let { array -> (0 until array.length()).map { array.getString(it) }.toSet() }
        fun norm(v: String) = v.replace(Regex("[\\s\\u00A0\\u200F\\u200E]+"), " ").trim()
        val missing = reference.map(::norm).toSet() - HomeProfileChrome.en.keys.map(::norm).toSet() -
            retiredKeys.map(::norm).toSet()
        assertTrue("مفاتيح اختفت من HomeProfileChrome: ${missing.sorted().joinToString(" ||| ")}", missing.isEmpty())
        // A retired key that comes back is as much a change as one that disappears, so the list stays true.
        val back = HomeProfileChrome.en.keys.map(::norm).toSet() intersect retiredKeys.map(::norm).toSet()
        assertTrue("مفاتيح اتشالت ورجعت: ${back.sorted().joinToString(" ||| ")}", back.isEmpty())
        val arabic = Regex("[\\u0600-\\u06FF]")
        for ((ar, en) in HomeProfileChrome.en) {
            assertTrue("Arabic leaked into English value for: $ar", !arabic.containsMatchIn(en))
            assertTrue("empty English for: $ar", en.isNotBlank())
            val arPh = Regex("\\{(\\w+)\\}").findAll(ar).map { it.groupValues[1] }.toSet()
            for (m in Regex("\\{(\\w+)\\}").findAll(en)) {
                assertTrue("invented placeholder ${m.value}: $ar", m.groupValues[1] in arPh)
            }
        }
    }

    @Test fun trFollowsChosenLanguageAndFillsTemplates() {
        val before = Strings.lang
        try {
            Strings.lang = "en"
            assertEquals("Home", HomeProfileChrome.tr("الرئيسية"))
            assertEquals("Page 12", HomeProfileChrome.tr("صفحة {page}", mapOf("page" to 12)))
            Strings.lang = "ar"
            assertEquals("الرئيسية", HomeProfileChrome.tr("الرئيسية"))
        } finally {
            Strings.lang = before
        }
    }

    @Test fun privacyCopyMatchesAllowBackupFalse() {
        val text = ProfileStaticCopy.PRIVACY_SECTIONS_PLAY.flatMap { it.paragraphs }.joinToString("\n")
        assertTrue("no Google automatic-backup copy claim", !text.contains("ممكن تتحفظ نسخة مشفرة في النسخة الاحتياطية بتاعة جوجل"))
        assertTrue(text.contains("مفيش نسخة منها في النسخة الاحتياطية التلقائية بتاعة جوجل"))
        assertTrue(HomeProfileChrome.en.keys.none { it.contains("ورعاية الأسرة") })
        assertTrue(HomeProfileChrome.en.values.none { it.contains("family care") })
    }
}
