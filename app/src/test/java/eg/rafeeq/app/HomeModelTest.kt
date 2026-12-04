package eg.rafeeq.app
import eg.rafeeq.app.config.*
import eg.rafeeq.app.ui.home.HomeModel
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
class HomeModelTest {
    private fun row(id: String, state: String?, title: String = "", desc: String = "", hidden: Boolean = false) = LiveCardRow(id, hidden, state, "", "", title, "", desc, "")
    private val live = LiveConfig(listOf(
        row("vault", "active", title = "خزنتي"), row("worship", "active", desc = "وصف جديد", hidden = false), row("bills", "hidden"),
        row("zzz", "active"), row("transit", "maintenance", title = "تنقّل")), LiveBanner(false, "", "", ""))
    private fun run(live: LiveConfig?, labels: Map<String, String>, disabled: Set<String>, order: List<String>?): String {
        val g = HomeModel.groups(true, live, labels, disabled, order).first()
        return g.title + "#" + g.cards.joinToString("~") { "${it.id}|${it.title}|${it.desc}" }
    }
    @Test fun matchesLegacyJs() {
        val expected = JSONArray(javaClass.getResource("/home_model_expected.json")!!.readText())
        val actual = listOf(
            run(null, emptyMap(), emptySet(), null),
            run(null, mapOf("services" to "  ورقك الجديد  ", "cards" to "x", "products" to "y"), emptySet(), null),
            run(live, mapOf("worship" to "لا يؤثر هنا"), setOf("schools"), null),
            run(live, emptyMap(), emptySet(), listOf("abroad", "vault", "nope")),
            run(null, emptyMap(), setOf("community"), null),
        )
        for (i in actual.indices) assertEquals("scenario $i", expected.getString(i), actual[i])
    }
}
