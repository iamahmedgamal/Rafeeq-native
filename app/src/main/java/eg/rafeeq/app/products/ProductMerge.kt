package eg.rafeeq.app.products

/**
 * Catalogue merge — port of legacy `src/utils/productMerge.js`
 * (mergeProductSources), kept pure.
 *
 * Two sources can feed the directory: the curated seed (Arabic name,
 * brand, verdict) and a catalogue source (Open Food Facts rows arriving
 * through a dashboard data pack). Identity is the barcode, never the row
 * id: an id collision between the sources once dropped 93 shopper-visible
 * barcodes from the legacy directory. So a shared GTIN is one product —
 * the seed row wins for every field it already carries, only its empty
 * fields fill from the catalogue — and different GTINs are different
 * products, catalogue ids namespaced `off:` so they can never collide
 * with a seed id.
 *
 * Native today ships one bundled pack, so nothing calls this yet; it is
 * the contract a future pack diff must merge through instead of
 * replacing the catalogue wholesale. GTIN comparison uses the canonical
 * GTIN-14 form (legacy compared raw strings; padding only widens matches
 * to the same product in another length, never merges distinct codes).
 */
object ProductMerge {

    fun merge(seedRows: List<Product>, catalogRows: List<Product>): List<Product> {
        val out = ArrayList<Product>(seedRows.size + catalogRows.size)
        val indexByGtin = HashMap<String, Int>()
        for (row in seedRows) {
            val gtin = BarcodeLogic.gtinOrNull(row.gtin)
            if (gtin != null) indexByGtin[BarcodeLogic.canonical(gtin)] = out.size
            out.add(row)
        }
        for (row in catalogRows) {
            val gtin = BarcodeLogic.gtinOrNull(row.gtin)
            val existingIndex = if (gtin == null) null
            else indexByGtin[BarcodeLogic.canonical(gtin)]
            if (existingIndex != null) {
                out[existingIndex] = fillEmpty(out[existingIndex], row)
                continue
            }
            val copy = row.copy(id = "off:" + (row.id ?: gtin ?: row.name))
            if (gtin != null) indexByGtin[BarcodeLogic.canonical(gtin)] = out.size
            out.add(copy)
        }
        return out
    }

    /** Seed wins; only empty seed fields fill from the catalogue row. */
    private fun fillEmpty(seed: Product, catalog: Product): Product = seed.copy(
        nameEn = seed.nameEn ?: catalog.nameEn,
        brand = seed.brand ?: catalog.brand,
        parent = seed.parent ?: catalog.parent,
        origin = seed.origin ?: catalog.origin,
        manufacture = seed.manufacture ?: catalog.manufacture,
        ownership = seed.ownership ?: catalog.ownership,
        // OFF identifies products, not boycott policy. A reviewed/negative row's
        // missing verdict source must never turn into a catalogue URL presented
        // as evidence for that verdict.
        campaign = seed.campaign,
        reason = seed.reason,
        campaignSource = seed.campaignSource,
        source = seed.source ?: catalog.source.takeUnless { seed.verdict in setOf("yes", "no") },
        verifiedAt = seed.verifiedAt ?: catalog.verifiedAt.takeUnless { seed.verdict in setOf("yes", "no") },
        aliases = if (seed.aliases.isEmpty()) catalog.aliases else seed.aliases,
        alternatives = if (seed.alternatives.isEmpty()) {
            catalog.alternatives
        } else {
            seed.alternatives
        },
    )
}
