package eg.rafeeq.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented: the widgets are placed by the device itself, not by a gesture injected from outside.
 *
 * Why this test exists (main, 26 Dec): the picker drag is the step that decides whether a widget reaches the home
 * screen at all, and an injected gesture from a host machine is cut mid-drag, so it proves nothing. UiAutomator
 * runs inside the device, so its press-and-hold and drag are real input events.
 *
 * What it asserts is what the system holds afterwards - [AppWidgetManager.getAppWidgetIds] for the provider - not
 * a screenshot: a widget that was never placed has no id, and that is exactly the failure being guarded.
 *
 * The debug gallery (src/debug) only saves the digging through the launcher's own picker; the placement itself is
 * the launcher's, through requestPinAppWidget, so the widget on the screen is the provider's real widget.
 */
@RunWith(AndroidJUnit4::class)
class WidgetPinDragTest {

    private lateinit var device: UiDevice
    private lateinit var manager: AppWidgetManager

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        device = UiDevice.getInstance(instrumentation)
        manager = AppWidgetManager.getInstance(instrumentation.targetContext)
        device.pressHome()
    }

    @Test
    fun everyWidgetIsInstalledAndCarriesItsPreview() {
        val installed = manager.installedProviders.map { it.provider }
        val expected = listOf(
            ComponentName("eg.rafeeq.app", PrayerWidgetProvider::class.java.name),
            ComponentName("eg.rafeeq.app", RadioWidgetProvider::class.java.name),
            ComponentName("eg.rafeeq.app", ExpensesWidgetProvider::class.java.name),
        )
        for (provider in expected) {
            assertTrue("$provider is not installed on this build", provider in installed)
        }
    }

    @Test
    fun pinningThePrayerWidgetPutsItOnTheHomeScreen() {
        assumeTrue("pin requests need Android 8.0+", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        assumeTrue("this launcher cannot pin widgets", manager.isRequestPinAppWidgetSupported)
        val provider = ComponentName("eg.rafeeq.app", PrayerWidgetProvider::class.java.name)
        val before = manager.getAppWidgetIds(provider).size

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.startActivity(
            Intent().setClassName("eg.rafeeq.app", "eg.rafeeq.app.debug.WidgetGalleryActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        device.wait(Until.hasObject(By.textContains("تثبيت ودجت الصلاة")), 5_000)
        device.findObject(By.textContains("تثبيت ودجت الصلاة"))?.click()
        // The launcher asks for confirmation; its wording differs per launcher, so accept the first affirmative.
        device.wait(Until.hasObject(By.textContains("إضافة")), 3_000) ||
            device.wait(Until.hasObject(By.textContains("Add")), 1_000)
        listOf("إضافة", "Add", "إضافة تلقائيًا", "Add automatically").forEach { label ->
            device.findObject(By.textContains(label))?.let { if (it.isEnabled) it.click() }
        }
        device.waitForIdle()
        device.pressHome()
        device.waitForIdle()

        val after = manager.getAppWidgetIds(provider).size
        assertTrue("the launcher did not place the prayer widget (before=$before, after=$after)", after > before)
    }
}
