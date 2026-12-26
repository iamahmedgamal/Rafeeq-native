package eg.rafeeq.app.products

/** Index only explicit catalog brand fields. No parent/company guess, logo similarity or SKU verdict inheritance. */
object ProductBrandGrouping {
    data class Group(val key: String, val name: String, val records: List<Product>) {
        val products: List<Product> get() = records.filter { it.identity != "brand" }
        val brandRecords: List<Product> get() = records.filter { it.identity == "brand" }
        // A real recorded brand asset only; do not use a SKU image as a fabricated brand mark.
        val logo: String? get() = records.mapNotNull { it.imageUrl?.takeIf { url -> url.startsWith("brand-logos/") } }.distinct().singleOrNull()
        val listed: Int get() = products.count { it.verdict.equals("yes", ignoreCase = true) }
        val reviewed: Int get() = products.count { it.verdict.equals("no", ignoreCase = true) }
        val unclassified: Int get() = products.size - listed - reviewed
        /** Only a directly recorded, sourced brand verdict. An all-red/all-green set of SKUs is not that. */
        val explicitVerdict: Product? get() {
            val candidates = brandRecords.filter {
                val exactName = listOf(it.name, it.nameEn).any { name -> ProductLogic.searchKey(name) == key }
                exactName && ProductSheetLogic.sourceUrl(it) != null &&
                    (it.verdict.equals("yes", true) || it.verdict.equals("no", true))
            }
            return candidates.singleOrNull()
        }
    }

    fun groups(products: List<Product>): List<Group> = products
        .mapNotNull { product -> ProductLogic.displayBrand(product)?.let { ProductLogic.searchKey(it) to product } }
        .filter { it.first.isNotBlank() }
        .groupBy({ it.first }, { it.second })
        .map { (key, records) -> Group(key, ProductLogic.displayBrand(records.first())!!, records) }

    /** Brand search is exact after folding. A bilingual alias is accepted only if two
     * names on one actual product share the same suffix after their brand prefix.
     * No guess from a SKU alias, loose prefix, parent, barcode or translated spelling. */
    fun find(groups: List<Group>, raw: String): Group? {
        if (BarcodeLogic.formattedDigitsOrNull(raw) != null) return null
        val query = ProductLogic.searchKey(raw)
        if (query.isBlank()) return null
        groups.singleOrNull { it.key == query }?.let { return it }
        val candidates = groups.filter { group ->
            group.brandRecords.any { record ->
                val direct = listOf(record.name, record.nameEn).any { ProductLogic.searchKey(it) == group.key }
                direct && record.aliases.any { ProductLogic.searchKey(it) == query }
            } || group.products.any { record ->
                // A source's Arabic and Latin names literally carry the same product suffix.
                // E.g. Arabic brand + "Pistachios Roasted" / Latin brand + same suffix.
                val ar = ProductLogic.searchKey(record.name)
                val en = ProductLogic.searchKey(record.nameEn)
                fun equivalent(aliasName: String, canonicalName: String): Boolean =
                    aliasName.startsWith(query + " ") && canonicalName.startsWith(group.key + " ") &&
                        aliasName.removePrefix(query + " ") == canonicalName.removePrefix(group.key + " ")
                (query.any { it in '\u0600'..'\u06ff' } && equivalent(ar, en)) ||
                    (group.key.any { it in '\u0600'..'\u06ff' } && equivalent(en, ar))
            }
        }
        return candidates.singleOrNull()
    }

    fun members(group: Group, query: String = "", classification: String = ProductLogic.CLASS_ALL): List<Product> =
        ProductLogic.filter(group.records, query, classification, ProductLogic.CATEGORY_ALL)

    /** Direct full barcode queries obey the scanner's canonical single-hit rule. */
    fun productResults(products: List<Product>, query: String, category: String): List<Product> {
        if (BarcodeLogic.gtinOrNull(query) != null) {
            val match = (BarcodeLogic.lookup(products, query) as? BarcodeLogic.Lookup.Found)?.product ?: return emptyList()
            return listOf(match).filter { category == ProductLogic.CATEGORY_ALL || ProductLogic.normaliseCategory(it.category) == ProductLogic.normaliseCategory(category) }
        }
        return ProductLogic.filter(products, query, ProductLogic.CLASS_ALL, category)
    }
}
