package eg.rafeeq.app.ui.kit

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class MotionHostSourceTest {
    private fun source(name: String): String {
        val roots = listOf(File("src/main/java"), File("app/src/main/java"))
        return File(roots.first { it.isDirectory }, "eg/rafeeq/app/" + name).readText()
    }

    @Test fun oneHostInsideScaffoldPaddedBoxOnePhysicalAnchorOneSheet() {
        val host = source("nav/AppHost.kt")
        val fab = source("ui/home/AskFab.kt")
        val home = source("ui/home/HomeRoute.kt")
        assertEquals(1, Regex("AskFabHost\\(").findAll(host).count())
        assertTrue(host.indexOf("Box(Modifier.padding(pad).fillMaxSize()") < host.indexOf("AskFabHost("))
        assertFalse(host.contains("ui.home.AskFab("))
        assertFalse(home.contains("AskRafeeqModalSheet("))
        assertFalse(fab.contains("measuredTabBarDp"))
        assertTrue(fab.contains("Modifier.padding(end = 16.dp, bottom = eg.rafeeq.app.ui.EdgeClearance.FAB_GAP_DP.dp)"))
        assertTrue(fab.contains("LocalLayoutDirection provides LayoutDirection.Ltr"))
        assertTrue(fab.contains("mutableLongStateOf(AskPill.tap)"))
        assertTrue(fab.contains("requested != consumedTap"))
        assertTrue(fab.contains("FAB_TOUCH_DP.dp"))
    }

    @Test fun onlyActualTimeChangesAndMotionEnvironmentGatesAttention() {
        val fab = source("ui/home/AskFab.kt")
        val prayer = source("ui/home/PrayerHero.kt")
        val motion = source("ui/kit/Motion.kt")
        assertTrue(fab.contains("MotionPolicy.attentionAllowed"))
        assertTrue(fab.contains("if (quiet) visibility.snapTo(target)"))
        assertFalse(fab.contains("rememberInfiniteTransition"))
        assertFalse(fab.contains("delay(12_000)"))
        assertTrue(prayer.contains("LaunchedEffect(countdownWords, suppressMotion)"))
        assertTrue(prayer.contains("MotionPolicy.timeIndicatorChanged"))
        assertTrue(motion.contains("ACTION_POWER_SAVE_MODE_CHANGED"))
        assertTrue(motion.contains("addTouchExplorationStateChangeListener"))
        assertTrue(motion.contains("Lifecycle.State.RESUMED"))
        assertTrue(motion.contains("unregisterReceiver(receiver)"))
    }
}
