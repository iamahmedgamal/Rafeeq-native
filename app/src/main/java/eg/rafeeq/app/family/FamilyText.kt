package eg.rafeeq.app.family

/**
 * utils/arPlural.js: Arabic counted nouns. 1 and 2 have their own forms, 3 to 10 the plural, 11 and up
 * the singular accusative. Digits stay Latin.
 */
object FamilyText {
    data class Forms(val zero: String? = null, val one: String, val two: String, val few: String, val many: String)

    val MEMBERS_FORMS = Forms(zero = "لا أفراد", one = "فرد واحد", two = "فردان", few = "أفراد", many = "فردًا")
    val REQUEST_TYPES_FORMS = Forms(one = "نوع طلب واحد", two = "نوعا طلب", few = "أنواع طلب", many = "نوع طلب")

    fun arCount(n: Int, forms: Forms): String {
        val count = Math.abs(n)
        if (count == 0) return forms.zero ?: "0 ${forms.many}"
        if (count == 1) return forms.one
        if (count == 2) return forms.two
        val word = if (count <= 10) forms.few else forms.many
        return "$count $word"
    }
}
