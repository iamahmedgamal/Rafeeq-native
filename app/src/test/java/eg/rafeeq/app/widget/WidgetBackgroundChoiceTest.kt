package eg.rafeeq.app.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The prayer widget draws its own card by default, even when a picture is chosen for the home prayer card
 * (Ahmed, 27 Dec). The picture comes back only when the dashboard opts it in, and this is that switch.
 */
class WidgetBackgroundChoiceTest {

    @Test
    fun aChosenPictureDoesNotReachTheWidgetOnItsOwn() {
        assertFalse(WidgetBackgroundChoice.showsPicture("preset:al-azhar-night", null))
        assertFalse(WidgetBackgroundChoice.showsPicture("preset:al-azhar-night", ""))
        assertFalse(WidgetBackgroundChoice.showsPicture("file:/data/user/0/eg.rafeeq.app/files/prayer-card-bg.webp", "0"))
        assertFalse(WidgetBackgroundChoice.showsPicture("preset:muhammad-ali", "false"))
    }

    @Test
    fun theDashboardCanPutThePictureBackOnTheWidget() {
        assertTrue(WidgetBackgroundChoice.showsPicture("preset:al-azhar-night", "1"))
        assertTrue(WidgetBackgroundChoice.showsPicture("file:/data/x.webp", "true"))
    }

    @Test
    fun anOptInWithNoPictureStillDrawsTheCard() {
        assertFalse(WidgetBackgroundChoice.showsPicture(null, "1"))
        assertFalse(WidgetBackgroundChoice.showsPicture("   ", "1"))
    }

    @Test
    fun theWidgetAsksTheChoiceInsteadOfTheBarePicture() {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        val provider = File(root, "eg/rafeeq/app/widget/PrayerWidgetProvider.kt").readText()
        assertTrue("the widget reads the opt-in",
            provider.contains("WidgetBackgroundChoice.showsPicture("))
        assertFalse("and never decides from the picture alone",
            provider.contains("val configured = prefs.getStringOrNull(KEY_BG)"))
    }
}
