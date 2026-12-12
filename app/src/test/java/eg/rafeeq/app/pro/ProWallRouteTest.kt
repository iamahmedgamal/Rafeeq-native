package eg.rafeeq.app.pro

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The vault and family walls render [eg.rafeeq.app.pro.ui.ProWall] inline. Its subscription slot has no billing seam,
 * so on the Play build it could only say «الاشتراك مش مفتوح لسه»: no store purchase, and the Play build hides the
 * manual route. Both walls now hand it the plans route instead, which is the one that reaches the store paywall in
 * Play and the manual screen on the website build.
 *
 * Source-level, like FrameEdgeGateTest: the behaviour is which route the call site passes, and a Compose render here
 * would prove the layout rather than the destination.
 */
class ProWallRouteTest {
    // Gradle runs unit tests from the module directory, so a path written from the repository root has to be tried
    // both ways rather than assumed.
    private fun src(path: String): String {
        val candidates = listOf(File(path), File(path.removePrefix("app/")))
        return candidates.firstOrNull { it.isFile }?.readText()
            ?: error("no source at $path from ${File("").absolutePath}")
    }

    @Test fun theWallOffersThePlansRouteWhenTheCallerHasOne() {
        val wall = src("app/src/main/java/eg/rafeeq/app/pro/ui/ProWall.kt")
        assertTrue("the wall takes an optional plans route", wall.contains("onOpenPlans: (() -> Unit)? = null"))
        assertTrue("and offers it instead of the dead card", wall.contains("if (onOpenPlans != null)"))
        assertTrue("with a button the person can press", wall.contains("RfButton(\"شوف الباقات\", onOpenPlans)"))
    }

    @Test fun bothWallsPassTheProfileProRoute() {
        for (path in listOf(
            "app/src/main/java/eg/rafeeq/app/vault/ui/VaultScreen.kt",
            "app/src/main/java/eg/rafeeq/app/family/ui/FamilyScreen.kt",
        )) {
            val text = src(path)
            assertTrue("$path hands the wall the plans route", text.contains("onOpenPlans = { nav.open(\"profile\", \"pro\") }"))
        }
    }

    @Test fun thePlansRouteIsTheOneTheSubscribeButtonUses() {
        val lane = src("app/src/main/java/eg/rafeeq/app/lanes/ProfileLane.kt")
        assertTrue("the account screen routes pro the same way", lane.contains("nav.push(\"pro\")"))
        assertTrue("and the profile lane renders that route", lane.contains("if (route == \"pro\")"))
        assertEquals(true, lane.contains("ProPaywallScreen"))
    }
}
