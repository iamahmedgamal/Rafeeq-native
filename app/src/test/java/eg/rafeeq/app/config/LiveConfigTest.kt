package eg.rafeeq.app.config
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class LiveConfigTest {
    private fun cfg(s: String) = liveConfiguration(JSONObject(s))
    @Test fun `wrong schema is null`() { assertNull(cfg("""{"schemaVersion":2}""")) }
    @Test fun `emergency cannot be hidden by legacy flag`() {
        val c = cfg("""{"schemaVersion":1,"cards":[{"id":"emergency","hidden":true},{"id":"bills","hidden":true}]}""")!!
        assertFalse(c.cards.first { it.id == "emergency" }.hidden); assertTrue(c.cards.first { it.id == "bills" }.hidden)
    }
    @Test fun `unknown and duplicate ids dropped, title capped at 65`() {
        val long = "ا".repeat(80)
        val c = cfg("""{"schemaVersion":1,"cards":[{"id":"nope"},{"id":"vault","title":"$long"},{"id":"vault","title":"x"}]}""")!!
        assertEquals(1, c.cards.size); assertEquals(65, c.cards[0].title.length)
    }
    @Test fun `override order first, hidden removed, rest keep base order`() {
        val c = cfg("""{"schemaVersion":1,"cards":[{"id":"vault","title":"V"},{"id":"bills","state":"hidden"}]}""")
        val out = applyLiveCards(listOf("services","bills","vault","schools"), { it }, c, false)
        assertEquals(listOf("vault","services","schools"), out.map { it.card }); assertEquals("V", out[0].liveTitle)
    }
    @Test fun `section state defaults active and banner target hidden is cleared`() {
        val c = cfg("""{"schemaVersion":1,"cards":[{"id":"vault","state":"maintenance","maintenance":"m"}],"banner":{"text":"t","target":"vault"}}""")
        assertEquals("maintenance", liveSection(c, "vault").state); assertEquals("active", liveSection(c, "bills").state)
        val d = cfg("""{"schemaVersion":1,"cards":[{"id":"vault","state":"hidden"}],"banner":{"target":"vault"}}""")
        assertEquals("", d!!.banner.target)
    }
    @Test fun `title precedence live then remote label then i18n`() {
        assertEquals("L", effectiveTitle("L", "R", "I", "F")); assertEquals("R", effectiveTitle("", " R ", "I", "F")); assertEquals("I", effectiveTitle(null, " ", "I", "F"))
    }
}
