package eg.rafeeq.app.widget

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the defect that shipped: the expenses widget and its quick-add
 * activity existed in code but were never registered in the manifest, so
 * the widget never appeared in the picker. Every widget provider and the
 * quick-add activity must stay declared, with a picker description and
 * preview layout in its provider info.
 */
class WidgetRegistrationTest {
    private fun read(path: String): String {
        val candidates = listOf(File(path), File("app/$path"), File("../app/$path"))
        val file = candidates.firstOrNull { it.isFile }
        assertTrue("missing $path (tried ${candidates.map { it.path }})", file != null)
        return file!!.readText()
    }

    @Test fun everyWidgetIsRegisteredInManifest() {
        val manifest = read("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains(".widget.PrayerWidgetProvider"))
        assertTrue(manifest.contains(".widget.ExpensesWidgetProvider"))
        assertTrue(manifest.contains(".widget.ExpenseQuickAddActivity"))
        assertTrue(manifest.contains("@xml/rafeeq_prayer_widget_info"))
        assertTrue(manifest.contains("@xml/rafeeq_widget_expenses_info"))
    }

    @Test fun widgetInfoHasDescriptionAndPreview() {
        val prayer = read("src/main/res/xml/rafeeq_prayer_widget_info.xml")
        val expenses = read("src/main/res/xml/rafeeq_widget_expenses_info.xml")
        assertTrue(prayer.contains("android:description"))
        assertTrue(prayer.contains("android:previewLayout"))
        assertTrue(expenses.contains("android:description"))
        assertTrue(expenses.contains("android:previewLayout"))
    }
}
