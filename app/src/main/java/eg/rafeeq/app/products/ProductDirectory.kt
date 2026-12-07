package eg.rafeeq.app.products

import org.json.JSONArray
import org.json.JSONObject

/** A user-entered product note. It is deliberately local: this snapshot has no reviewed product catalogue. */
data class ProductSuggestion(
    val name: String,
    val brand: String,
    val barcode: String,
    val note: String,
    val createdAt: Long
)

object ProductDirectory {
    const val STORE_KEY = "rfq_product_suggestions_v1"

    fun normaliseBarcode(raw: String): String = raw.filter(Char::isDigit).map { it.digitToInt().digitToChar() }.joinToString("")

    /** Mod-10 validation for common GTIN lengths. A valid checksum does not identify a product or its origin. */
    fun isValidGtin(raw: String): Boolean {
        val code = normaliseBarcode(raw)
        if (code.length !in setOf(8, 12, 13, 14)) return false
        val check = code.last().digitToIntOrNull() ?: return false
        val body = code.dropLast(1).reversed()
        val sum = body.mapIndexed { index, char ->
            val digit = char.digitToIntOrNull() ?: return false
            digit * if (index % 2 == 0) 3 else 1
        }.sum()
        return (10 - (sum % 10)) % 10 == check
    }

    fun cleanSuggestion(name: String, brand: String, barcode: String, note: String): ProductSuggestion? {
        val cleanName = name.trim().replace(Regex("\\s+"), " ")
        val cleanBrand = brand.trim().replace(Regex("\\s+"), " ")
        val cleanNote = note.trim().replace(Regex("\\s+"), " ")
        val code = normaliseBarcode(barcode)
        if (cleanName.length !in 2..80) return null
        if (cleanBrand.length > 60 || cleanNote.length > 240) return null
        if (code.isNotEmpty() && !isValidGtin(code)) return null
        return ProductSuggestion(cleanName, cleanBrand, code, cleanNote, 0L)
    }

    fun encode(items: List<ProductSuggestion>): String = JSONArray().apply {
        items.forEach { item ->
            put(JSONObject().apply {
                put("name", item.name)
                put("brand", item.brand)
                put("barcode", item.barcode)
                put("note", item.note)
                put("createdAt", item.createdAt)
            })
        }
    }.toString()

    /** The suggestions as they really stand; [decode] keeps the list-only answer for the callers that need it. */
    fun decodeState(raw: String?): eg.rafeeq.app.storage.Stored<List<ProductSuggestion>> =
        eg.rafeeq.app.storage.StoredRead.parse(raw) { text -> decodeStrict(text) }

    private fun decodeStrict(raw: String): List<ProductSuggestion> {
        val array = JSONArray(raw)
        return (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val name = obj.optString("name").trim()
            if (name.isBlank()) return@mapNotNull null
            ProductSuggestion(
                name = name,
                brand = obj.optString("brand"),
                barcode = normaliseBarcode(obj.optString("barcode")),
                note = obj.optString("note"),
                createdAt = obj.optLong("createdAt")
            )
        }
    }

    fun decode(raw: String?): List<ProductSuggestion> = runCatching {
        val array = JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val name = obj.optString("name").trim()
            if (name.isBlank()) return@mapNotNull null
            ProductSuggestion(
                name = name,
                brand = obj.optString("brand"),
                barcode = normaliseBarcode(obj.optString("barcode")),
                note = obj.optString("note"),
                createdAt = obj.optLong("createdAt")
            )
        }
    }.getOrDefault(emptyList())

    fun add(items: List<ProductSuggestion>, suggestion: ProductSuggestion, now: Long): List<ProductSuggestion> {
        val saved = suggestion.copy(createdAt = now)
        val duplicate = items.any {
            it.name.equals(saved.name, ignoreCase = true) &&
                (saved.barcode.isBlank() || it.barcode == saved.barcode)
        }
        return if (duplicate) items else listOf(saved) + items
    }
}
