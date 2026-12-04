package parity.expenses

import eg.rafeeq.app.expenses.CustomCategories
import eg.rafeeq.app.expenses.ExpensesLog
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parity for eg.rafeeq.app.expenses.CustomCategories against BudgetPanel.jsx:79-88.
 * Fixture: app/src/test/resources/expenses/custom-cats.json (node native/parity/expenses/gen-custom-cats.js).
 * Ids differ by design: legacy used `custom_<uuid>`, the ruling for the native build is `custom_<n>`.
 */
class CustomCategoriesParityTest {

    private fun fixture(): JSONObject {
        val stream = javaClass.classLoader.getResourceAsStream("expenses/custom-cats.json")
            ?: error("expenses/custom-cats.json missing from the test classpath")
        return JSONObject(stream.readBytes().decodeToString())
    }

    private fun items(o: JSONArray): List<CustomCategories.Item> = (0 until o.length()).map { i ->
        val row = o.getJSONObject(i)
        CustomCategories.Item(row.getString("id"), row.getString("label"))
    }

    private fun builtinLabels(): List<String> {
        val array = fixture().getJSONArray("builtin")
        return (0 until array.length()).map { array.getString(it) }
    }

    @Test
    fun addMatchesLegacyRules() {
        val cases = fixture().getJSONArray("cases")
        assertEquals(7, cases.length())
        val builtin = builtinLabels()
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val input = items(case.getJSONArray("items"))
            val expected = case.getJSONObject("expected")
            val got = CustomCategories.add(input, case.getString("raw"), builtin)
            val name = case.getString("name")
            assertEquals("$name ok", expected.getBoolean("ok"), got.ok)
            val expectedRows = expected.getJSONArray("items")
            val expectedLabels = (0 until expectedRows.length()).map { expectedRows.getJSONObject(it).getString("label") }
            assertEquals("$name labels", expectedLabels, got.items.map { it.label })
            if (expected.getBoolean("ok")) {
                val id = requireNotNull(got.id) { "$name: expected an id" }
                assertEquals("$name id", CustomCategories.nextId(input), id)
                assertEquals("$name last item", id, got.items.last().id)
            } else {
                assertNull("$name id", got.id)
                assertEquals("$name unchanged", input.map { it.id }, got.items.map { it.id })
            }
        }
    }

    @Test
    fun idsAreStableAndSkipTakenNumbers() {
        val items = listOf(CustomCategories.Item("custom_3", "أ"), CustomCategories.Item("custom_1", "ب"))
        assertEquals("custom_4", CustomCategories.nextId(items))
        val added = CustomCategories.add(items, "ج", emptyList())
        assertTrue(added.ok)
        assertEquals("custom_4", added.id)
        assertEquals("ج", CustomCategories.labelOf("custom_4", added.items))
        assertNull(CustomCategories.labelOf("custom_9", added.items))
        assertFalse(CustomCategories.add(items, "ب", emptyList()).ok)
    }

    @Test
    fun storageRoundTripsLegacyShapes() {
        // Object rows keep their id; bare strings and id-less rows get a positional id; junk is dropped.
        val legacy = """[{"id":"custom_7","label":" بنزين "},{"label":"مكتبة"},"دروس",{"id":"","label":"كتب"},{"nope":1}]"""
        val read = CustomCategories.read(legacy)
        assertEquals(listOf("custom_7", "custom_2", "custom_3", "custom_4"), read.map { it.id })
        assertEquals(listOf("بنزين", "مكتبة", "دروس", "كتب"), read.map { it.label })
        val roundTripped = CustomCategories.read(CustomCategories.write(read))
        assertEquals(read.map { it.id to it.label }, roundTripped.map { it.id to it.label })
        assertEquals(0, CustomCategories.read("not json").size)
        assertEquals(0, CustomCategories.read(null).size)
    }

    @Test
    fun customIdsStayUnknownToTheBuiltinTable() {
        // By design: BudgetTotals and ExpensesLog keep grouping by id and fall back for custom ones.
        assertEquals("other", ExpensesLog.catOf("custom_1").id)
        assertEquals(ExpensesLog.EXPENSE_CATS.last().label, ExpensesLog.catOf("custom_1").label)
    }
}
