package eg.rafeeq.app.notif

import eg.rafeeq.app.i18n.WorshipChrome
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Notification text reaches the screen through a runtime variable — `WorshipChrome.tr(text)` in NotifReceiver — so
 * the push-time guard, which reads literal `tr("…")` calls, cannot see it. That gap is how five Arabic notification
 * strings sat in English mode unnoticed (20 Dec). This test reads the notif sources and fails on any Arabic string
 * that has no English entry, so the variable lookup stops being a blind spot.
 */
class NotifEnglishCoverageTest {

    private val arabic = Regex("[\\u0600-\\u06FF]")

    @Test fun everyNotificationStringHasEnglish() {
        val roots = listOf("src/main/java/", "app/src/main/java/")
        val dir = roots.map { File(it + "eg/rafeeq/app/notif") }.firstOrNull { it.isDirectory }
        assertTrue("the notif sources must be found to be scanned", dir != null)
        val files = dir!!.listFiles { f -> f.name.endsWith(".kt") }?.toList().orEmpty()
        assertTrue("the notif sources must be found to be scanned", files.isNotEmpty())
        val missing = LinkedHashSet<String>()
        val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
        for (file in files) {
            for (line in file.readLines()) {
                val trimmed = line.trimStart()
                // Comments quote the texts on purpose (AdviceDays explains why a reminder is sent the evening
                // before); only what reaches the screen is scanned.
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) continue
                for (m in literal.findAll(line)) {
                    val text = m.groupValues[1]
                    if (text.length < 4 || !arabic.containsMatchIn(text)) continue
                    if (WorshipChrome.en.containsKey(text)) continue
                    missing += file.name + ": " + text
                }
            }
        }
        assertTrue(
            "notification strings with no English entry: " + missing.joinToString(" | "),
            missing.isEmpty(),
        )
    }
}
