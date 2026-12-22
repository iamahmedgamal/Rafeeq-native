package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.nav.NavTargets
import eg.rafeeq.app.nav.UNIFIED_TRANSPORT_ROUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * وصل البحث الموحّد بالتنقل (أحمد، ٢١ ديسمبر ٢٠٢٦): الراوت بيتفتح بـpush جوه تاب المواصلات،
 * والرجوع بيرجّع نفس القسم اللي المستخدم جاي منه — مش الرئيسية.
 */
class UnifiedTransportNavigationTest {

    @Test
    fun openingUnifiedTransportPushesInsideTransitLane() {
        val nav = NavState()
        nav.open("transit")
        val before = nav.stack.toList()
        openUnifiedTransport(nav)
        assertEquals("transit", nav.current.tab)
        assertEquals(UNIFIED_TRANSPORT_ROUTE, nav.current.route)
        assertEquals(before.size + 1, nav.stack.size)
        assertEquals(before, nav.stack.dropLast(1))
        assertTrue(nav.canGoBack)
        assertTrue(isUnifiedTransportRoute(nav.current.route))
    }

    @Test
    fun backReturnsToTransitRootInsteadOfHome() {
        val nav = NavState()
        nav.open("transit")
        val previous = nav.current
        openUnifiedTransport(nav)
        nav.back()
        assertEquals(previous, nav.current)
        assertEquals("transit", nav.current.tab)
        assertEquals(null, nav.current.route)
        assertFalse(isUnifiedTransportRoute(nav.current.route))
        assertTrue(nav.canGoBack)
        nav.back()
        assertEquals("home", nav.current.tab)
        assertFalse(nav.canGoBack)
    }

    @Test
    fun backRestoresExactIncomingTransitRoute() {
        val incomingRoutes = listOf(
            "metro", "trains", "intercity", "buses", "stands", "brt", "lrt", "monorail",
            "community", "microbus", "suggest", "best",
        )
        for (incomingRoute in incomingRoutes) {
            val nav = NavState()
            nav.open("transit", incomingRoute)
            val before = nav.stack.toList()
            openUnifiedTransport(nav)
            assertEquals("lane for $incomingRoute", "transit", nav.current.tab)
            assertTrue("route for $incomingRoute", isUnifiedTransportRoute(nav.current.route))
            nav.back()
            assertEquals("back did not restore $incomingRoute", before, nav.stack.toList())
            assertEquals(incomingRoute, nav.current.route)
        }
    }

    @Test
    fun unifiedSearchDoesNotReplaceExistingTransportSections() {
        val existingSections = listOf(
            "metro", "trains", "intercity", "buses", "stands", "brt", "lrt", "monorail", "planner",
        )
        for (section in existingSections) {
            assertFalse("collides with $section", isUnifiedTransportRoute(section))
        }
        assertFalse(isUnifiedTransportRoute(null))
    }

    @Test
    fun unifiedSearchIsNotRegisteredAsAnotherTab() {
        assertFalse(UNIFIED_TRANSPORT_ROUTE in NavState.TABS)
        assertFalse(NavTargets.isAllowed(UNIFIED_TRANSPORT_ROUTE))
        assertTrue(NavTargets.isAllowed("transit"))
    }

    @Test
    fun repeatedVisitsDoNotAccumulateAfterBack() {
        val nav = NavState()
        nav.open("transit", "intercity")
        val before = nav.stack.toList()
        repeat(3) {
            openUnifiedTransport(nav)
            assertEquals(before.size + 1, nav.stack.size)
            assertTrue(isUnifiedTransportRoute(nav.current.route))
            nav.back()
            assertEquals(before, nav.stack.toList())
        }
    }
}
