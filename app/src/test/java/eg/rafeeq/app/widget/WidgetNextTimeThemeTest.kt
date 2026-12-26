package eg.rafeeq.app.widget

import eg.rafeeq.app.ui.theme.NightModes
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class WidgetNextTimeThemeTest {
    private fun root(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    @Test fun roomyGridAndCompactPrioritizeNextTimeAtAllFontScales() {
        val grid=WidgetBounds(287,249)
        val compact=WidgetBounds(250,110)
        for (font in listOf(1f,1.3f,1.5f,2f)) {
            assertFalse(WidgetLayoutPolicy.prayerTimeOnly(grid,font))
            assertFalse(WidgetLayoutPolicy.prayerTimeOnly(compact,font))
            assertEquals(font>=1.3f,WidgetLayoutPolicy.prayerAccessibleGrid(grid,font))
            assertEquals(font>=1.5f,WidgetLayoutPolicy.prayerAccessibleCompact(compact,font))
            assertEquals(font>=1.5f,WidgetLayoutPolicy.prayerTimeOnly(WidgetBounds(250,40),font))
        }
    }
    @Test fun readyStateNeverSuppressesNextPrayerTimeForFontScale() {
        val provider=File(root(),"java/eg/rafeeq/app/widget/PrayerWidgetProvider.kt").readText()
        val ready=provider.substringAfter("is WidgetState.Ready -> {").substringBefore("val summary =")
        assertTrue(ready.contains("setViewVisibility(R.id.widget_next_time, View.VISIBLE)"))
        assertFalse(ready.contains("setViewVisibility(R.id.widget_next_time, View.GONE)"))
        assertFalse(ready.contains("fontScale >= 1.8f"))
    }
    @Test fun accessibleHeroUsesFiniteWeightedTimeBoxAndSameIds() {
        val layouts=File(root(),"res/layout")
        for (name in listOf("rafeeq_widget_prayer_4x2_accessible","rafeeq_widget_prayer_4x2_compact_accessible")) {
            val text=File(layouts,"$name.xml").readText()
            val capsule=text.substringAfter("android:id=\"@+id/widget_next_time\"").substringBefore("/>")
            assertTrue(capsule.contains("android:layout_height=\"0dp\""))
            assertTrue(capsule.contains("android:layout_weight=\"1.25\""))
            assertTrue(capsule.contains("android:autoSizeTextType=\"uniform\""))
            assertTrue(text.contains("@+id/widget_countdown"))
            assertTrue(text.contains("@+id/widget_strip_5"))
            assertTrue(text.contains("@+id/widget_note"))
        }
    }
    @Test fun amoledModeIsExplicitAndSharedWithoutChangingNormalPalette() {
        assertTrue(NightModes.isAmoled("amoled"))
        assertFalse(NightModes.isAmoled("dark"))
        assertFalse(NightModes.isDark("system",false))
        assertTrue(NightModes.isDark("system",true))
        val folder=File(root(),"res/drawable")
        for (name in listOf("rafeeq_widget_black_prayer","rafeeq_widget_black_surface")) assertTrue(File(folder,"$name.xml").readText().contains("#000000"))
        for (name in listOf("rafeeq_widget_radio_surface","rafeeq_widget_expenses_surface","rafeeq_widget_scrim","rafeeq_widget_action_circle","rafeeq_widget_live_pill")) {
            assertEquals(File(folder,"$name.xml").readText(),File(folder,"${name}_explicit_light.xml").readText())
            assertEquals(File(root(),"res/drawable-night/$name.xml").readText(),File(folder,"${name}_explicit_dark.xml").readText())
        }
        val palette=File(root(),"java/eg/rafeeq/app/widget/WidgetPalette.kt").readText()
        assertTrue(palette.contains("PrefsStore(context.applicationContext).get(\"theme\")"))
        for (provider in listOf("Prayer","Radio","Expenses")) assertTrue(palette.contains("${provider}WidgetProvider.refreshAll(context)"))
    }
}
