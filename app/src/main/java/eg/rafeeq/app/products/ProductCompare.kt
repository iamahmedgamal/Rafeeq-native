package eg.rafeeq.app.products

/**
 * Pure side-by-side comparison builder for a scanned/viewed product against one of its
 * documented alternatives (or another catalog product). Uses only verified fields already
 * present on the models — never invents missing origin, ownership, or status values.
 */
object ProductCompare {
    data class Row(val labelKey: String, val left: String, val right: String)

    data class Comparison(
        val leftTitle: String,
        val rightTitle: String,
        val rows: List<Row>,
    )

    fun compareWithAlternative(
        product: Product,
        alternative: ProductAlternative,
        catalogMatch: Product? = null,
    ): Comparison {
        if (catalogMatch != null) return compareProducts(product, catalogMatch)
        val rows = buildList {
            add(Row("الشركة الأم", clean(product.parent), "—"))
            add(Row("بلد المنشأ", clean(product.origin), "—"))
            add(Row("التصنيع", clean(product.manufacture), "—"))
            add(Row("الملكية", clean(product.ownership), "—"))
            add(Row("الحالة / الملاحظة", clean(product.reason ?: product.verdict), clean(alternative.reason)))
            add(Row("المصدر", clean(product.source ?: product.campaignSource), clean(alternative.source)))
        }.filterNot { it.left == "—" && it.right == "—" }
        return Comparison(product.name, alternative.name, rows)
    }

    fun compareProducts(left: Product, right: Product): Comparison {
        val rows = buildList {
            add(Row("العلامة", clean(left.brand), clean(right.brand)))
            add(Row("الشركة الأم", clean(left.parent), clean(right.parent)))
            add(Row("بلد المنشأ", clean(left.origin), clean(right.origin)))
            add(Row("التصنيع", clean(left.manufacture), clean(right.manufacture)))
            add(Row("الملكية", clean(left.ownership), clean(right.ownership)))
            add(Row("الحالة / الملاحظة", clean(left.reason ?: left.verdict), clean(right.reason ?: right.verdict)))
            add(Row("آخر مراجعة", clean(left.verifiedAt), clean(right.verifiedAt)))
        }.filterNot { it.left == "—" && it.right == "—" }
        return Comparison(left.name, right.name, rows)
    }

    private fun clean(value: String?): String = value?.trim()?.takeIf { it.isNotEmpty() } ?: "—"
}
