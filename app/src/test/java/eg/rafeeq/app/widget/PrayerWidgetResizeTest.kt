package eg.rafeeq.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Muse (2026-12-17): a resized widget stretched the old RemoteViews and never redrew, so the tall
 * layout's rows stayed empty until the next scheduled update. The provider had no resize hook at
 * all. This is a source guard: the hook itself needs an AppWidgetManager and cannot run on the JVM,
 * so the test locks the override and its render call in place instead of pretending to exercise it.
 */
class PrayerWidgetResizeTest {

    private fun providerSource(): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, "eg/rafeeq/app/widget/PrayerWidgetProvider.kt").readText()
    }

    @Test
    fun measuredFourByTwoDoesNotPickTallRows() {
        assertEquals("DEFAULT", PrayerWidgetProvider.sizeOf(287, 249).name)
        assertEquals("TALL", PrayerWidgetProvider.sizeOf(287, 250).name)
        assertEquals("TALL", PrayerWidgetProvider.sizeOf(250, 320).name)
        assertEquals("SMALL", PrayerWidgetProvider.sizeOf(249, 320).name)
        assertEquals("ROW", PrayerWidgetProvider.sizeOf(287, 109).name)
        assertEquals("ROW", PrayerWidgetProvider.sizeOf(250, 40).name)
        assertEquals("COMPACT", PrayerWidgetProvider.sizeOf(250, 110).name)
        assertEquals("TALL_COMPACT", PrayerWidgetProvider.sizeOf(250, 180).name)
    }

    @Test
    fun legacyPixelsAreNormalizedTogetherAndDpIsNotRescaled() {
        assertEquals(WidgetBounds(250, 110), WidgetLayoutPolicy.legacy(750, 330, 3f, 411, 914))
        assertEquals(WidgetBounds(250, 40), WidgetLayoutPolicy.legacy(750, 120, 3f, 411, 914))
        assertEquals(WidgetBounds(250, 180), WidgetLayoutPolicy.legacy(750, 540, 3f, 411, 914))
        assertEquals(WidgetBounds(287, 249), WidgetLayoutPolicy.legacy(287, 249, 2.625f, 411, 914))
        assertTrue(WidgetLayoutPolicy.resizeBoundsOnly(110, 480, 60, 380, 3f))
        assertTrue(WidgetLayoutPolicy.resizeBoundsOnly(330, 1440, 180, 1140, 3f))
        assertTrue(WidgetLayoutPolicy.resizeBoundsOnly(146, 420, 60, 220, 3f))
        assertEquals(null, WidgetLayoutPolicy.legacy(0, 0, 3f, 411, 914))
    }

    @Test
    fun numericCountdownIsMinuteRoundedAndNeverNegative() {
        assertEquals("01:01", PrayerCountdown.numericLabel(3_600_001L))
        assertEquals("00:01", PrayerCountdown.numericLabel(1L))
        assertEquals("", PrayerCountdown.numericLabel(0L))
    }

    @Test
    fun theWidgetRedrawsWhenItIsResized() {
        val source = providerSource()
        assertTrue(
            "the provider must override onAppWidgetOptionsChanged",
            source.contains("override fun onAppWidgetOptionsChanged(")
        )
        val hook = source.substringAfter("override fun onAppWidgetOptionsChanged(").substringBefore("override fun onReceive")
        assertTrue(
            // The hook redraws the resized widget. It used to be checked by the parameter's name; the provider
            // calls render(context, manager, widgetId), so both spellings count and the behaviour is what is guarded.
            "the resize hook must redraw that widget",
            hook.contains("render(context, manager, widgetId)") || hook.contains("render(context, manager, appWidgetId)")
        )
    }
}
