package eg.rafeeq.app.expenses

import eg.rafeeq.app.expenses.Json

/**
 * Custom expense categories from src/components/BudgetPanel.jsx:31,79-88.
 *
 * Legacy stored an array of {id:'custom_'+uuid,label}. Main's ruling: keep the legacy key and label
 * shape (`rfq_budget_categories`) but use synthetic ids `custom_<n>` so they are stable and readable;
 * `EXPENSE_CATS` is not migrated and BudgetTotals keeps grouping by id.
 */
object CustomCategories {
    const val KEY = "rfq_budget_categories"
    const val MAX = 20
    private const val LABEL_CAP = 30

    data class Item(val id: String, val label: String)

    /**
     * Reads the legacy array. Rows that are objects keep their stored id (uuid ids included);
     * bare strings and rows without an id get `custom_<position>`.
     */
    fun read(text: String?): List<Item> {
        val parsed = runCatching { Json.asArray(Json.parse(text ?: "[]")) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<Item>()
        val usedIds = mutableSetOf<String>()
        for ((index, raw) in parsed.withIndex()) {
            val label = when (raw) {
                is String -> raw
                is Map<*, *> -> Json.string(raw["label"])
                else -> null
            }?.trim()?.take(LABEL_CAP) ?: continue
            if (label.isEmpty()) continue
            // Position-based ids can collide with a stored id (row 0 holds custom_2,
            // the bare row 1 would mint custom_2 again) and two categories sharing an
            // id file expenses under whichever label is looked up first. Mint unique.
            var id = (raw as? Map<*, *>)?.let { Json.string(it["id"]) }?.takeIf { it.isNotBlank() } ?: "custom_${index + 1}"
            if (id in usedIds) id = nextId(out)
            usedIds.add(id)
            out.add(Item(id, label))
        }
        return out.take(MAX)
    }

    fun write(items: List<Item>): String = Json.write(items.map { linkedMapOf<String, Any?>("id" to it.id, "label" to it.label) })

    /** `custom_<n>` with n one past the highest numeric suffix already in use. */
    fun nextId(items: List<Item>): String {
        val highest = items.mapNotNull { item ->
            item.id.removePrefix("custom_").takeIf { it != item.id }?.toIntOrNull()
        }.maxOrNull() ?: 0
        return "custom_${highest + 1}"
    }

    data class AddResult(val ok: Boolean, val items: List<Item>, val id: String?)

    /**
     * BudgetPanel.jsx:79-88. Rejects a blank label, a 21st category, and any duplicate of a built-in
     * or existing custom label. Rejections change nothing, exactly like legacy.
     */
    fun add(items: List<Item>, raw: String?, builtinLabels: List<String>): AddResult {
        val label = (raw ?: "").trim().take(LABEL_CAP)
        if (label.isEmpty() || items.size >= MAX) return AddResult(false, items, null)
        val taken = (builtinLabels + items.map { it.label }).any { it == label }
        if (taken) return AddResult(false, items, null)
        val item = Item(nextId(items), label)
        return AddResult(true, items + item, item.id)
    }

    /** Label for a stored category id, or null when it is not a custom one. */
    fun labelOf(id: String?, items: List<Item>): String? = items.firstOrNull { it.id == id }?.label
}
