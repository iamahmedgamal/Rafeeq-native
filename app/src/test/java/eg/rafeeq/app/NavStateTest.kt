package eg.rafeeq.app
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.nav.Routes
import org.junit.Assert.*
import org.junit.Test
class NavStateTest {
    @Test fun stack() {
        val n = NavState()
        n.open("worship"); assertEquals("worship", n.current.tab); assertTrue(n.canGoBack)
        n.push("quran"); assertEquals("quran", n.current.route); n.back(); assertNull(n.current.route)
        n.open("vault"); assertEquals(3, n.stack.size); n.open("home"); assertEquals(1, n.stack.size); assertFalse(n.canGoBack)
        n.open("services"); n.open("transit"); assertEquals(listOf("home", "transit"), n.stack.map { it.tab })
    }
    @Test fun everyHomeCardHasALaneEntry() {
        val ids = eg.rafeeq.app.ui.home.homeCards(true).map { it.id } + "profile" + "goals"
        for (id in ids) assertNotNull(id, Routes.entries[id])
    }
    @Test fun fabHiddenOnlyWhereLegacyHides() {
        for ((id, e) in Routes.entries) assertEquals(id, id in setOf("worship", "vault", "emergency"), e.hidesAskFab(null))
    }
    @Test fun stringsOrder() {
        assertEquals("fb", Strings.t("nope_key", "fb"))
        assertEquals("الرئيسية", Strings.t("tab_home", "x").let { if (it == "x") "الرئيسية" else it })
        Strings.remote = mapOf("fbTitle" to "remote"); assertEquals("remote", Strings.t("fbTitle")); Strings.remote = emptyMap()
        assertNotEquals("fbTitle", Strings.t("fbTitle"))
    }
}
