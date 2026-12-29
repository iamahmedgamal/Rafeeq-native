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
    fun enlargedGridOnlyUsesTheRoomyMeasuredStrip() {
        val wide = WidgetBounds(286, 249)
        assertEquals(false, WidgetLayoutPolicy.prayerAccessibleGrid(wide, 1.0f))
        assertTrue(WidgetLayoutPolicy.prayerAccessibleGrid(wide, 1.3f))
        assertTrue(WidgetLayoutPolicy.prayerAccessibleGrid(wide, 1.5f))
        assertTrue(WidgetLayoutPolicy.prayerAccessibleGrid(wide, 2.0f))
        // One dp taller than the designed card must not lose the strip (Claude, 27 Dec 2026).
        assertTrue(WidgetLayoutPolicy.prayerAccessibleGrid(WidgetBounds(287, 250), 1.5f))
        assertTrue(WidgetLayoutPolicy.prayerAccessibleGrid(WidgetBounds(287, 320), 1.5f))
        assertEquals(false, WidgetLayoutPolicy.prayerAccessibleGrid(WidgetBounds(250, 180), 2.0f))
        assertEquals(false, WidgetLayoutPolicy.prayerAccessibleGrid(WidgetBounds(250, 110), 2.0f))
        assertEquals(false, WidgetLayoutPolicy.prayerAccessibleGrid(WidgetBounds(250, 40), 2.0f))
    }

    @Test
    fun expensesTallOnlyWhenItsHeadlineAndFooterHaveRoom() {
        assertTrue(WidgetLayoutPolicy.expensesTall(WidgetBounds(286, 249), 1.0f))
        for (font in listOf(1.3f, 1.5f, 2.0f)) {
            assertEquals(false, WidgetLayoutPolicy.expensesTall(WidgetBounds(286, 249), font))
        }
        for (height in listOf(40, 110, 180)) {
            assertEquals(false, WidgetLayoutPolicy.expensesTall(WidgetBounds(250, height), 1.0f))
        }
    }

    @Test
    fun allWidgetLayoutAutosizeRangesAreStrictAtDefaultFont() {
        val root = listOf(File("src/main/res/layout"), File("app/src/main/res/layout")).first { it.isDirectory }
        val layouts = root.listFiles().orEmpty().filter { it.name.startsWith("rafeeq_widget_") && it.extension == "xml" }
        assertTrue("the entire layout set is checked", layouts.size >= 17)
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val ns = "http://schemas.android.com/apk/res/android"
        for (file in layouts) {
            val elements = factory.newDocumentBuilder().parse(file).getElementsByTagName("*")
            for (index in 0 until elements.length) {
                val element = elements.item(index) as org.w3c.dom.Element
                val min = element.getAttributeNS(ns, "autoSizeMinTextSize")
                val max = element.getAttributeNS(ns, "autoSizeMaxTextSize")
                if (min.isBlank() || max.isBlank()) continue
                val minDefault = min.removeSuffix("sp").removeSuffix("dp").toFloat()
                val maxDefault = max.removeSuffix("sp").removeSuffix("dp").toFloat()
                for (scale in listOf(0.85f, 1.0f)) {
                    val minAtScale = minDefault * if (min.endsWith("sp")) scale else 1f
                    val maxAtScale = maxDefault * if (max.endsWith("sp")) scale else 1f
                    assertTrue("${file.name}: invalid autosize $min..$max at $scale", maxAtScale > minAtScale)
                }
            }
        }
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
        // Ahmed's law (27 Dec): Western digits, and no leading zero on the hour — «1:01», never «01:01».
        assertEquals("1:01", PrayerCountdown.numericLabel(3_600_001L))
        assertEquals("0:01", PrayerCountdown.numericLabel(1L))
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

    /**
     * Ahmed (27 Dec): on the smallest card at double text the clock time has to be on screen.
     * The 110x110 frame at font 2.0 showed neither the time nor the countdown (internalClip,
     * visible=none): the countdown kept its lines and the hero had no bounded height, so the
     * frame clipped both. The countdown stands down first and the hero is weighted, so autosize
     * shrinks the time instead of the card pushing it out.
     */
    @Test
    fun smallestCardAtDoubleTextKeepsThePrayerTimeAndDropsTheCountdown() {
        assertTrue(WidgetLayoutPolicy.prayerSmallTimeOnly(WidgetBounds(110, 110), 2.0f))
        assertTrue(WidgetLayoutPolicy.prayerSmallTimeOnly(WidgetBounds(110, 110), 1.5f))
        assertEquals(false, WidgetLayoutPolicy.prayerSmallTimeOnly(WidgetBounds(110, 110), 1.0f))
        assertEquals(false, WidgetLayoutPolicy.prayerSmallTimeOnly(WidgetBounds(250, 110), 2.0f))
        assertEquals(false, WidgetLayoutPolicy.prayerSmallTimeOnly(WidgetBounds(286, 249), 2.0f))
        assertTrue(WidgetLayoutPolicy.prayerSmallDropsDate(WidgetBounds(110, 110), 2.0f))
        assertEquals(false, WidgetLayoutPolicy.prayerSmallDropsDate(WidgetBounds(110, 110), 1.0f))

        val layouts = listOf(File("src/main/res/layout"), File("app/src/main/res/layout"))
            .first { it.isDirectory }
        val small = File(layouts, "rafeeq_widget_prayer_2x2.xml").readText()
        val time = small.substringAfter("@+id/widget_next_time").substringBefore("/>")
        // The pill hugs its text now: wrap_content inside a centred, weighted FrameLayout, capped at
        // 40dp. A weighted TextView was laid out at its whole share, so maxHeight never applied and
        // the gold capsule drew 72dp tall on the 110dp card at font 1.3.
        assertTrue("the time hugs its text", time.contains("layout_height=\"wrap_content\""))
        assertTrue("the time is capped", time.contains("maxHeight=\"40dp\""))
        assertTrue("the time is centred in its box", time.contains("layout_gravity=\"center\""))
        val box = small.substringBefore("@+id/widget_next_time").substringAfterLast("<FrameLayout")
        assertTrue("the time sits in a weighted box", box.contains("layout_weight=\"1\""))
        val label = small.substringAfter("@+id/widget_next_label").substringBefore("/>")
        assertTrue("the label must stay on one line", label.contains("maxLines=\"1\""))
        val countdown = small.substringAfter("@+id/widget_countdown").substringBefore("/>")
        assertTrue("the countdown shrinks instead of clipping when it does show",
            countdown.contains("android:autoSizeTextType=\"uniform\""))

        // The policy alone changed nothing: it was written and tested on 27 Dec but the provider never called
        // it, so a 110x110 card at font 2.0 still clipped its countdown and lost the time (run 52425874477,
        // wmat-prayer-light-110x110-f2.0 internalClip=true). The call sites are the gate.
        val provider = providerSource()
        assertTrue("the countdown stands down on the small card at enlarged text",
            provider.contains("WidgetLayoutPolicy.prayerSmallTimeOnly(bounds, fontScale)"))
        assertTrue("the small card drops its date at enlarged text",
            provider.contains("WidgetLayoutPolicy.prayerSmallDropsDate(bounds, fontScale)"))
    }

    /**
     * Main (29 Dec 2026), on the 250x144 frame at font 2.0: the six times vanished, «باقي على الفجر»
     * shrank to «الفجر», the capsule was cut by the frame edge and the progress line sat outside the
     * rounded corners. «متسقطش معلومة قبل ما تسقط ديكور»: at double text this card keeps the strip and
     * the counter and drops the Hijri/Gregorian line instead.
     */
    @Test
    fun compactCardAtDoubleTextKeepsTheTimesAndDropsTheDateLine() {
        assertTrue(WidgetLayoutPolicy.prayerCompactKeepsTimes(WidgetBounds(250, 144), 2.0f))
        assertEquals(false, WidgetLayoutPolicy.prayerCompactKeepsTimes(WidgetBounds(250, 144), 1.5f))
        assertEquals(false, WidgetLayoutPolicy.prayerCompactKeepsTimes(WidgetBounds(250, 144), 1.0f))
        assertEquals(false, WidgetLayoutPolicy.prayerCompactKeepsTimes(WidgetBounds(286, 249), 2.0f))
        // 250x110 at double text cannot hold the strip and the label and the time: that card keeps its
        // shipped behaviour (run 52443420075 clipped widget_next_label and widget_next_time there).
        assertEquals(false, WidgetLayoutPolicy.prayerCompactKeepsTimes(WidgetBounds(250, 110), 2.0f))
        assertTrue(WidgetLayoutPolicy.prayerCompactKeepsTimes(WidgetBounds(250, 130), 2.0f))

        val provider = providerSource()
        assertTrue("the strip stays when the date line stands down",
            provider.contains("fontScale >= 1.3f && !compactKeepsTimes"))
        assertTrue("largeText alone must not hide the strip on the card that keeps its times",
            provider.contains("(largeText && !accessibleGrid) && !compactKeepsTimes"))
        assertTrue("the date line stands down at double text",
            provider.contains("dateLine.isEmpty() || dateStandsDown || compactKeepsTimes"))
        assertTrue("the label keeps its full sentence",
            provider.contains("accessibleCompact && !compactKeepsTimes"))
        assertTrue("the brand badge leaves the place line its room",
            provider.contains("if (accessibleCompact && compactKeepsTimes) views.setViewVisibility(R.id.widget_logo, View.GONE)"))

        val layouts = listOf(File("src/main/res/layout"), File("app/src/main/res/layout")).first { it.isDirectory }
        val small = File(layouts, "rafeeq_widget_prayer_2x2.xml").readText()
        val smallBar = small.substringAfter("@+id/widget_progress").substringBefore("/>")
        assertTrue("the progress line never touches the frame edge",
            smallBar.contains("layout_marginBottom=\"2dp\"") && smallBar.contains("layout_marginStart=\"8dp\"") &&
                smallBar.contains("layout_marginEnd=\"8dp\""))
        val compact = File(layouts, "rafeeq_widget_prayer_4x2_compact_accessible.xml").readText()
        val bar = compact.substringAfter("@+id/widget_progress").substringBefore("/>")
        // Main (29 Dec 2026): at double text the six columns drew into each other («2:4511:57»). The strip's
        // size is capped in dp, not sp, so the font setting cannot widen it past what six columns hold; the
        // rest of the card still scales. No ellipsis and no overlap: shrink the type, never cut the data.
        for (i in 0..5) {
            val time = compact.substringAfter("@+id/widget_strip_time_$i").substringBefore("/>")
            val label = compact.substringAfter("@+id/widget_strip_label_$i").substringBefore("/>")
            assertTrue("strip time $i is capped in dp",
                time.contains("autoSizeMaxTextSize=\"11dp\"") && !time.contains("autoSizeMaxTextSize=\"12sp\""))
            assertTrue("strip label $i is capped in dp",
                label.contains("autoSizeMaxTextSize=\"10dp\"") && !label.contains("autoSizeMaxTextSize=\"11sp\""))
            assertTrue("strip time $i never ellipsises", time.contains("maxLines=\"1\""))
        }
        assertTrue("the card keeps 10dp above its first line",
            compact.contains("android:paddingTop=\"10dp\""))
        val place = compact.substringAfter("@+id/widget_place").substringBefore("/>")
        assertTrue("the place line keeps its font padding so the ascender is not cut at double text",
            place.contains("android:includeFontPadding=\"true\""))
        assertTrue("the progress line stays inside the rounded corners",
            bar.contains("layout_marginBottom=\"2dp\"") && bar.contains("layout_marginStart=\"8dp\"") &&
                bar.contains("layout_marginEnd=\"8dp\""))
    }
}
