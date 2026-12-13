package eg.rafeeq.app
import eg.rafeeq.app.ui.home.OrderEditor
import org.junit.Assert.assertEquals
import org.junit.Test
class OrderEditorTest {
    private val ids = listOf("a", "b", "c", "d", "e")
    private fun j(l: List<String>?) = if (l == null) "null" else l.joinToString(",", "[", "]") { "\"$it\"" }
    @Test fun matchesLegacyJs() {
        // Expected: the same functions run in node (copied from HomeHub.jsx).
        val actual = listOf(
            j(OrderEditor.move(ids, "a", -1)), j(OrderEditor.move(ids, "a", 1)), j(OrderEditor.move(ids, "e", 1)), j(OrderEditor.move(ids, "c", -1)), j(OrderEditor.move(ids, "zz", 1)),
            j(OrderEditor.drop(ids, "a", 3)), j(OrderEditor.drop(ids, "e", 0)), j(OrderEditor.drop(ids, "c", 2)), j(OrderEditor.drop(ids, "c", null)), j(OrderEditor.drop(ids, "zz", 1)),
            OrderEditor.nearest(listOf(50f to 50f, 150f to 50f, 50f to 150f, 150f to 150f), 140f, 60f, 0).toString(),
            OrderEditor.nearest(listOf(50f to 50f, 150f to 50f, 100f to 50f), 100f, 50f, 0).toString(),
            OrderEditor.nearest(listOf(null, 10f to 10f), 0f, 0f, 3).toString(),
            OrderEditor.nearest(emptyList(), 0f, 0f, 2).toString(),
        ).joinToString(",", "[", "]")
        val expected = javaClass.getResource("/oe_expected.json")!!.readText().trim().replace(Regex("\\s"), "")
        assertEquals(expected, actual.replace(Regex("\\s"), ""))
    }
}
