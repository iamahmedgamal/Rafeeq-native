package eg.rafeeq.app.products

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import eg.rafeeq.app.core.ArabicDigits.latinDigits

/**
 * Products catalogue («دليل المنتجات») — batch 1: bundled data + directory.
 *
 * Data provenance: converted verbatim from legacy `src/data/productsSeed.js`
 * (EGYPT_PRODUCTS_SEED), 375 items, pack `products` v1. The bundled
 * asset is the floor; a dashboard diff may replace it later through the
 * data-packs manifest (Ahmed's data direction: base data in the APK, server
 * read is only the version manifest). No network read on screen open.
 *
 * Truth rules carried from legacy:
 *  - a verdict is a sourced claim, never a ruling by the app: listed items
 *    say «مقاطعة» (red, Ahmed 2026-12-14), reviewed items say
 *    «مش في قائمة المقاطعة» with the hedge that this is not a clean bill;
 *    absence from the catalogue means «معندناش معلومات كفاية», never a
 *    clean bill;
 *  - alternatives have TWO layers with distinct labels: product-specific
 *    entries from the review record, and category-level suggestions
 *    labelled «بدائل من نفس التصنيف» — the category layer is never
 *    presented as a direct alternative to the product itself.
 */
data class ProductAlternative(val name: String, val source: String?, val reason: String?)

data class Product(
    val id: String?,
    val name: String,
    val nameEn: String?,
    val gtin: String?,
    val brand: String?,
    val parent: String?,
    val origin: String?,
    val manufacture: String?,
    val ownership: String?,
    /** "listed" (211) or "reviewed" (164) in the bundled pack. */
    val classification: String,
    /** "yes" when listed, "no" when reviewed-not-listed. */
    val verdict: String,
    val campaign: String?,
    val reason: String?,
    val campaignSource: String?,
    val source: String?,
    val verifiedAt: String?,
    val category: String,
    val aliases: List<String>,
    val alternatives: List<ProductAlternative>,
    /**
     * The product image from the data itself (`imageUrl`, or the bundled pack's
     * `logo` path resolved to the site host) — never invented. Null when the
     * record carries none; the UI shows a clean placeholder then.
     */
    val imageUrl: String? = null,
    /**
     * What the row's verdict is about: "product" (a barcode) or "brand" (no barcode; the row stands for the
     * brand, keyed `name:<slug>`). Main, 20 Dec: the 12 Egyptian brands with no barcode stay in the directory
     * rather than disappear from a search for their name.
     */
    val identity: String = "product",
    /**
     * Where the verdict comes from: "source" (a published page) or "decision" (a recorded decision). The sheet
     * has to say which one, because they are different claims (main, 20 Dec).
     */
    val verdictBasis: String? = null,
    /**
     * What a published verdict rests on, when the dashboard says: `explicit` (the source states the brand is not on
     * the list) or `absent` (the brand is missing from the published list, so the verdict rests on that absence).
     * Display only — it never changes the verdict — and null for rows no pack has touched.
     */
    val sourceStatus: String? = null,
)

object ProductCatalog {

    /**
     * The one pack id for this catalogue — the same id registered in
     * `DataPacks.REGISTRY` (`Pack("products", "data/products.json")`), which
     * is what the dashboard manifest downloads against. This used to read
     * "products-egypt": `DataPacks.readText` returned null for the unknown
     * id, so every load silently fell back to the bundled asset and a
     * dashboard diff could never reach the screen.
     */
    const val PACK_ID = "products"

    /** The verdict-only pack (see DataPacks.REGISTRY): applied over the merged catalogue by gtin. */
    const val VERDICT_PACK_ID = "productVerdicts"

    /** A barcode is at least this long; the catalogue carries rows that are not (18 of them, 21 Dec). */
    const val MIN_GTIN_DIGITS = 8

    /**
     * Rows the last read of the verdict pack refused, with the reason. Written to logcat at read time and kept here
     * for a caller that wants them; there is no diagnostics screen reading it yet, and this comment says so rather
     * than claiming a reader that does not exist.
     */
    @Volatile var lastSkippedVerdictRows: List<String> = emptyList()
        private set
    const val ASSET = "data/products.json"

    /**
     * Open Food Facts rows for Egypt, bundled on 2026-12-15 from the web repo's
     * data/off-egypt-2026-12-15 branch. They are merged into the curated seed by GTIN, never
     * replacing it: the seed row wins every field it carries and only its empty fields fill
     * (ProductMerge). Without them the directory held 363 barcodes; with them it holds ~6,400.
     */
    val OFF_ASSETS = listOf("data/productsOffEgypt.json", "data/productsOffEgypt622.json")

    // Process cache: seed + two OFF assets are ~3.3MB and ~6,500 rows;
    // re-entering the screen must not re-read/re-parse/re-merge them.
    // Keyed by the installed pack identity so a dashboard diff landing
    // mid-process is picked up on the next entry, never served stale.
        // One field, not two (main, 25 Dec): the key and the value it belongs to were separate volatiles written
        // one after the other, so a reader on another thread could pair the new value with the old key.
    @Volatile private var cache: Pair<String, List<Product>>? = null

    /** Installed dashboard diff when present, otherwise the bundled asset, plus the OFF rows. */
    fun load(context: Context): List<Product> {
        // The verdicts are a pack of their own (VERDICT_PACK_ID): a new verdicts release left the product cache
        // key untouched, so the list kept serving the old verdicts until the process died.
        val key = eg.rafeeq.app.datapacks.DataPacks.installedVersion(context, PACK_ID).toString() +
            ":" + eg.rafeeq.app.datapacks.DataPacks.installedHash(context, PACK_ID) +
            ":" + eg.rafeeq.app.datapacks.DataPacks.installedVersion(context, VERDICT_PACK_ID).toString() +
            ":" + eg.rafeeq.app.datapacks.DataPacks.installedHash(context, VERDICT_PACK_ID)
        cache?.let { (k, list) -> if (k == key) return list }
        return synchronized(this) {
            val hit = cache
            if (hit != null && hit.first == key) hit.second
            else loadFresh(context).also { if (it.isNotEmpty()) cache = key to it }
        }
    }

    /**
     * Verdicts published from the dashboard, applied over the merged catalogue by gtin.
     *
     * The catalogue itself (2 MB of rows) stays a build asset: it is not what changes daily. The verdict is, and a
     * verdict edited on the dashboard has to reach the app without a build (Ahmed, 21 Dec: «نعدّل من الداشبورد وما
     * نعطّلش اللانش»). The pack carries verdicts only — gtin plus the fields a verdict is made of — so an absent or
     * unreadable pack leaves every row exactly as the merged catalogue had it.
     */
    private fun loadFresh(context: Context): List<Product> = runCatching {
        val text = eg.rafeeq.app.datapacks.DataPacks.readText(context, PACK_ID)
            ?: context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val seed = parse(text)
        val catalog = OFF_ASSETS.flatMap { name ->
            val json = runCatching {
                context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()
            if (json == null) emptyList() else runCatching { parse(json) }.getOrDefault(emptyList())
        }
        val merged = if (catalog.isEmpty()) seed else ProductMerge.merge(seed, catalog)
        val verdicts = parseVerdicts(verdictPackText(context))
        // A patch for a barcode the catalogue does not carry would look published and do nothing, so it is reported
        // with the rest of the refusals instead of vanishing.
        val unmatched = ProductLogic.unmatchedGtins(merged, verdicts.patches)
        lastSkippedVerdictRows = verdicts.skipped + unmatched.map { "$it: no catalogue row with this gtin" }
        if (verdicts.skipped.isNotEmpty() || unmatched.isNotEmpty()) {
            android.util.Log.w(
                "ProductVerdicts",
                "refused ${verdicts.skipped.size} pack rows and ${unmatched.size} unmatched: " +
                    (verdicts.skipped + unmatched).take(5),
            )
        }
        ProductLogic.applyVerdicts(merged, verdicts.patches)
    }.getOrDefault(emptyList())

    /** The installed verdict pack, or null when the dashboard never published one. */
    private fun verdictPackText(context: Context): String? = runCatching {
        eg.rafeeq.app.datapacks.DataPacks.readInstalledText(context, VERDICT_PACK_ID)
    }.getOrNull()

    /**
     * The verdict pack, read strictly enough that a bad row can never rewrite a good verdict.
     *
     * Contract agreed with the dashboard (21 Dec): `{"items":[...]}` (a bare array is accepted too), each row naming
     * `gtin`, `verdict`, `source`, `verdictBasis` or `basis`, and `sourceStatus` (`explicit` / `absent`, display only).
     * The verdict is `yes` or `no` and nothing else — a third value is refused, never guessed at. A gtin shorter than
     * eight digits cannot be a barcode, so it is refused too.
     *
     * Nothing is dropped in silence: every refused row comes back in [VerdictPack.skipped] with its reason, which the
     * catalogue logs, so a row that stops applying is visible instead of quietly disappearing.
     */
    fun parseVerdicts(text: String?): VerdictPack {
        if (text.isNullOrBlank()) return VerdictPack()
        return runCatching {
            val body = text.trimStart()
            val items = if (body.startsWith("[")) JSONArray(body) else {
                val root = JSONObject(body)
                root.optJSONArray("items") ?: root.optJSONArray("rows") ?: JSONArray()
            }
            val patches = LinkedHashMap<String, ProductLogic.VerdictPatch>()
            val skipped = ArrayList<String>()
            val seenCanonical = HashMap<String, String>()
            val ambiguous = HashSet<String>()
            for (i in 0 until items.length()) {
                val row = items.optJSONObject(i) ?: continue
                // BarcodeLogic.clean, not latinDigits (build review, 25 Dec): clean also drops the spaces and
                // dashes a published row can carry, so the key this map is built with is the same key the catalogue
                // row produces below. latinDigits alone left "6221 0301 23456" as its own key, matched nothing, and
                // the verdict vanished in silence.
                val suppliedGtin = row.str("gtin")
                if (suppliedGtin == null) { skipped += "row $i: no gtin"; continue }
                val rawGtin = BarcodeLogic.gtinOrNull(suppliedGtin)
                if (rawGtin == null) {
                    skipped += "$suppliedGtin: not a valid GS1 barcode"; continue
                }
                val verdict = row.str("verdict")?.lowercase()
                if (verdict != "yes" && verdict != "no") {
                    skipped += "$rawGtin: verdict «${row.str("verdict")}» is neither yes nor no"; continue
                }
                // The publisher refuses a row with no https source, and so must the reader: a verdict that arrives
                // without one would rewrite the verdict while leaving the row's old citation in place — a boycott
                // claim standing next to a page that says the opposite. Same condition as the publisher, literally.
                val source = row.str("source")?.trim().orEmpty()
                if (ProductSheetLogic.httpsUrl(source) == null) {
                    skipped += "$rawGtin: no https source"; continue
                }
                val canonical = BarcodeLogic.canonical(rawGtin)
                if (canonical in ambiguous) { skipped += "$rawGtin: duplicate barcode identity"; continue }
                val previous = seenCanonical.put(canonical, rawGtin)
                if (previous != null) {
                    patches.remove(previous)
                    ambiguous += canonical
                    skipped += "$previous / $rawGtin: duplicate barcode identity"
                    continue
                }
                patches[rawGtin] = ProductLogic.VerdictPatch(
                    verdict = verdict,
                    classification = row.str("classification"),
                    basis = row.str("verdictBasis") ?: row.str("basis"),
                    source = source,
                    reason = row.str("reason")?.let(::latinDigits),
                    verifiedAt = row.str("verifiedAt"),
                    sourceStatus = row.str("sourceStatus")?.lowercase()
                        ?.takeIf { it == "explicit" || it == "absent" },
                )
            }
            VerdictPack(patches, skipped)
        }.getOrDefault(VerdictPack())
    }

    /** What one read of the verdict pack produced: the rows that apply, and the rows refused with their reason. */
    data class VerdictPack(
        val patches: Map<String, ProductLogic.VerdictPatch> = emptyMap(),
        val skipped: List<String> = emptyList(),
    )

    fun parse(text: String): List<Product> {
        // Two on-disk shapes, same rows: the data-pack envelope
        // ({"pack":...,"items":[...]}) and the seed file as generated for
        // assets ({"EGYPT_PRODUCTS_SEED":[...]}, services.json style).
        // Accept both so the screen works whichever file lands; pack
        // shape wins if a file somehow carries both keys.
        val body = text.trimStart()
        val items = if (body.startsWith("[")) JSONArray(body) else {
            val root = JSONObject(body)
            root.optJSONArray("items")
                ?: root.optJSONArray("EGYPT_PRODUCTS_SEED")
                ?: JSONArray()
        }
        return buildList(items.length()) {
            for (i in 0 until items.length()) {
                val row = items.optJSONObject(i) ?: continue
                val name = row.str("name") ?: continue
                add(
                    Product(
                        id = row.str("id"),
                        name = latinDigits(name),
                        nameEn = row.str("nameEn")?.let(::latinDigits),
                        // Stored cleaned, for the same reason the pack's key is: applyVerdicts and unmatchedGtins
                        // compare this against the pack's keys, and a raw row never met a cleaned key.
                        gtin = BarcodeLogic.formattedDigitsOrNull(row.str("gtin")),
                        brand = row.str("brand")?.let(::latinDigits),
                        parent = row.str("parent")?.let(::latinDigits),
                        origin = row.str("origin")?.let(::latinDigits),
                        manufacture = row.str("manufacture")?.let(::latinDigits),
                        ownership = row.str("ownership")?.let(::latinDigits),
                        identity = row.str("identity") ?: "product",
                        verdictBasis = row.str("verdictBasis"),
                        sourceStatus = row.str("sourceStatus")?.lowercase()?.takeIf { it == "explicit" || it == "absent" },
                        classification = row.str("classification") ?: "unknown",
                        verdict = row.str("verdict") ?: "unknown",
                        campaign = row.str("campaign")?.let(::latinDigits),
                        reason = row.str("reason")?.let(::latinDigits),
                        campaignSource = row.str("campaignSource"),
                        source = row.str("source"),
                        verifiedAt = row.str("verifiedAt"),
                        category = ProductLogic.normaliseCategory(row.str("category") ?: ""),
                        aliases = row.strings("aliases").map(::latinDigits),
                        alternatives = row.alternatives(),
                        imageUrl = ProductLogic.resolveImageUrl(
                            // The generated catalogue writes `image` (the bundled pack wrote `imageUrl`/`logo`): without
                            // this the photo the data carries was never read at all (20 Dec).
                            row.str("imageUrl") ?: row.str("logo") ?: row.str("image")
                        ),
                    )
                )
            }
        }
    }

    private fun JSONObject.str(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }

    private fun JSONObject.strings(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                array.optString(i).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }

    private fun JSONObject.alternatives(): List<ProductAlternative> {
        val array = optJSONArray("alternatives") ?: return emptyList()
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                val name = row.str("name") ?: continue
                add(ProductAlternative(latinDigits(name), row.str("source"), row.str("reason")?.let(::latinDigits)))
            }
        }
    }
}

/** Pure directory logic — unit-tested without Android or org.json. */
object ProductLogic {

    /**
     * One verdict as the dashboard publishes it. Every field is optional: the pack overrides only what it carries,
     * so a row that names just a verdict keeps the catalogue's own basis and source rather than losing them.
     */
    data class VerdictPatch(
        val verdict: String? = null,
        val classification: String? = null,
        val basis: String? = null,
        val source: String? = null,
        val reason: String? = null,
        val verifiedAt: String? = null,
        val sourceStatus: String? = null,
    )

    /**
     * Applies published verdicts over the catalogue by gtin. Rows with no gtin, and rows the pack does not name,
     * come back untouched — a verdict pack can change what a row says, never whether the row exists.
     */
    /** The gtins a pack names that no catalogue row carries — published, applied to nothing, so reported. */
    fun unmatchedGtins(rows: List<Product>, patches: Map<String, VerdictPatch>): List<String> {
        if (patches.isEmpty()) return emptyList()
        val present = rows.mapNotNull { row -> BarcodeLogic.gtinOrNull(row.gtin)?.let(BarcodeLogic::canonical) }
            .groupingBy { it }.eachCount()
        return patches.keys.filter { supplied ->
            val key = BarcodeLogic.gtinOrNull(supplied)?.let(BarcodeLogic::canonical)
            key == null || present[key] != 1
        }
    }

    fun applyVerdicts(rows: List<Product>, patches: Map<String, VerdictPatch>): List<Product> {
        if (patches.isEmpty()) return rows
        val canonicalPatches = patches.entries.mapNotNull { (key, patch) ->
            BarcodeLogic.gtinOrNull(key)?.let(BarcodeLogic::canonical)?.let { it to patch }
        }.groupBy({ it.first }, { it.second })
        val counts = rows.mapNotNull { BarcodeLogic.gtinOrNull(it.gtin)?.let(BarcodeLogic::canonical) }
            .groupingBy { it }.eachCount()
        return rows.map { row ->
            val key = BarcodeLogic.gtinOrNull(row.gtin)?.let(BarcodeLogic::canonical) ?: return@map row
            if (counts[key] != 1) return@map row
            val patch = canonicalPatches[key]?.singleOrNull() ?: return@map row
            val source = ProductSheetLogic.httpsUrl(patch.source) ?: return@map row
            val verdict = patch.verdict ?: return@map row
            val derivedClass = when (verdict) {
                "yes" -> CLASS_LISTED
                "no" -> CLASS_REVIEWED
                else -> return@map row
            }
            // A changed decision cannot inherit an old citation, reason, campaign or date.
            // A contrary classification must never override the validated verdict.
            row.copy(
                verdict = verdict, classification = derivedClass, verdictBasis = patch.basis,
                source = source, reason = patch.reason, verifiedAt = patch.verifiedAt,
                campaign = null, campaignSource = null, sourceStatus = patch.sourceStatus,
            )
        }
    }

    const val CLASS_ALL = "all"
    const val CLASS_LISTED = "listed"
    const val CLASS_REVIEWED = "reviewed"
    /**
     * No verdict at all: the product has no row in the reference we follow. It stays in the directory and leaves
     * the boycott list (main, 20 Dec) - calling it `reviewed` would be a claim without a source.
     */
    const val CLASS_UNLISTED = "unlisted"
    const val CATEGORY_ALL = "all"

    /** Category keys in display order with Arabic labels. */
    val CATEGORIES: List<Pair<String, String>> = listOf(
        "food" to "أكل",
        "drinks" to "مشروبات",
        "snacks" to "سناكس",
        "dairy" to "ألبان",
        "personal" to "عناية شخصية",
        "cleaning" to "تنظيف",
        "baby" to "أطفال",
        "water" to "مياه",
        "canned" to "معلبات",
        "other" to "تصنيف غير محدد",
    )

    fun categoryLabel(key: String): String =
        CATEGORIES.firstOrNull { it.first == normaliseCategory(key) }?.second
            ?: key.trim()

    /** Site host the bundled pack's relative `logo` paths (`/product-logos/…`) live on. */
    const val IMAGE_HOST = "https://rafeeq-eg.pages.dev"

    /**
     * The image URL a record actually carries, or null. Absolute https passes;
     * a site-relative path resolves against [IMAGE_HOST]; anything else (http,
     * javascript:, a bare word) is refused rather than guessed at.
     */
    fun resolveImageUrl(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
        return when {
            value.startsWith("https://") && value.length > 8 -> value
            value.startsWith("/") -> IMAGE_HOST + value
            value.startsWith("product-logos/") -> "$IMAGE_HOST/$value"
            // A bundled brand mark is an ASSET, not a URL: it stays relative so [ProductImageLogic] can load it from
            // the APK. Refusing it here dropped the mark for every row that carried one and, because `logo` wins over
            // `image`, also dropped the OpenFoodFacts photo those rows had (main, 21 Dec).
            value.startsWith("brand-logos/") && value.length > "brand-logos/".length -> value
            else -> null
        }
    }

    /**
     * The name a screen prints. A record whose name is empty must not draw a blank line: the person still needs to
     * know what the row is, and a barcode or a supplier code is never a product name (Ahmed, 6 Dec: no number stands
     * in for a name; 21 Dec: «منتج بدون اسم — {brand}»). One function, so every screen says it the same way.
     */
    fun productTitle(product: Product): String {
        val name = displayName(product.name).trim()
        val brand = displayBrand(product)

        val numericName =
            name.isNotEmpty() &&
                name.none { it.isLetter() } &&
                BarcodeLogic.clean(name).isNotEmpty()

        if (
            name.isNotEmpty() &&
            !isCodeLike(name) &&
            !numericName
        ) {
            return if (
                brand != null &&
                name.equals(brand, ignoreCase = true)
            ) {
                if (product.identity != "brand") latinName(product)?.takeIf { candidate ->
                    val candidateKey = searchKey(candidate)
                    // The catalog sometimes puts only the brand in name, but publishes a
                    // multi-word SKU in nameEn. Show that actual name, never invent a translation.
                    candidateKey.startsWith(searchKey(brand) + " ") ||
                        (candidateKey.split(" ").size >= 2 && product.aliases.none { searchKey(it) == candidateKey })
                } ?: brand else brand
            } else {
                name
            }
        }

        return if (brand != null) {
            "منتج بدون اسم — $brand"
        } else {
            "منتج بدون اسم"
        }
    }

    fun isCodeLike(value: String?): Boolean {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return false
        // Arabic means a name, whatever digits are glued to it: «داجستيف250غ» and «كوكيز18قطعه» are products, and
        // the older rule hid them behind «منتج بدون اسم» because a size was written without a space (21 Dec).
        if (text.any { it in '\u0600'..'\u06FF' }) return false
        if (text.all { it in '0'..'9' }) return true
        if (text.any { it.isWhitespace() }) return false
        if (text.contains('@')) return true
        // A supplier's item number: one token, at least five characters, and at least two of each — «3316993OH» is a
        // code, while «HYALO4», «V8», «7up», «u5» and «B12» are names with a digit in them.
        val digits = text.count { it in '0'..'9' }
        val letters = text.count { it.isLetter() }
        // No lowercase letter: «3316993OH» is a supplier number, while «750ml» is a size written the way a person
        // writes it. Both the app and the web use this rule — one rule, two surfaces.
        return text.length >= 5 && digits >= 2 && letters >= 2 && text.none { it.isLowerCase() }
    }

    /**
     * The Latin name a screen prints under the Arabic one, or null when there is nothing honest to print: a code
     * (a barcode, a supplier's item number), a value with no Latin letters, or the same line the Arabic name
     * already says (review, 21 Dec: the sheet printed «3316993OH» under the fixed Arabic name).
     */
    fun latinName(product: Product): String? {
        val en = displayName(product.nameEn ?: "").trim()
        if (en.isEmpty()) return null
        if (isCodeLike(en)) return null
        if (en.none { it in 'A'..'Z' || it in 'a'..'z' }) return null
        if (en.equals(displayName(product.name).trim(), ignoreCase = true)) return null
        return en
    }

    /** Display name with Western digits (the digits rule: Arabic-Indic only in the Mushaf). */
    fun displayBrand(product: Product): String? {
        val brand = displayName(product.brand.orEmpty()).trim()
        if (brand.isEmpty()) return null
        if (isCodeLike(brand)) return null

        val digits = BarcodeLogic.clean(brand)

        if (digits.isNotEmpty() && brand.none { it.isLetter() }) {
            return null
        }

        val gtin = BarcodeLogic.clean(product.gtin)

        if (
            gtin.isNotEmpty() &&
            digits.isNotEmpty() &&
            brand.none { it.isLetter() } &&
            BarcodeLogic.canonical(digits) == BarcodeLogic.canonical(gtin)
        ) {
            return null
        }

        return brand
    }

    fun guideSubtitle(product: Product): String? {
        val title = productTitle(product).trim()
        val name = displayName(product.name).trim()
        val hasUsableName = name.isNotEmpty() && !isCodeLike(name)

        return listOfNotNull(
            latinName(product),
            displayBrand(product)?.takeIf { hasUsableName },
        )
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { it.equals(title, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .joinToString(" · ")
            .takeIf { it.isNotEmpty() }
    }

    fun guideAlternatives(product: Product): List<AlternativesLayer> {
        if (!matchesClassification(product, CLASS_LISTED)) {
            return emptyList()
        }

        if (product.verdict != "yes") {
            return emptyList()
        }

        // Ahmed (22 Dec, from his video): «بدائل من نفس التصنيف» repeated under every row of a 6669-product
        // list is noise, not help - the same three brands under every item. The category layer belongs in the
        // detail sheet, where «بدّل منتجك» is the feature. The row keeps the inline review-record layer only.
        return alternativesLayers(product).filter { it.label != CATEGORY_LABEL }.mapNotNull { layer ->
            val items = layer.items
                .filter { alternative ->
                    val name = displayName(alternative.name).trim()

                    name.isNotEmpty() &&
                        !name.equals("null", ignoreCase = true) &&
                        !isCodeLike(name) &&
                        name.any { it.isLetter() }
                }
                .distinctBy {
                    displayName(it.name).trim().lowercase()
                }

            if (items.isEmpty()) {
                null
            } else {
                AlternativesLayer(
                    label = layer.label,
                    items = items,
                )
            }
        }
    }

    fun displayName(name: String): String = name.map { ch ->
        when (ch) {
            in '٠'..'٩' -> '0' + (ch - '٠')
            in '۰'..'۹' -> '0' + (ch - '۰')
            else -> ch
        }
    }.joinToString("")

    /**
     * Label normalisation only (documented in the conversion validation):
     * the two Arabic-labelled strays and the personal/personal-care split
     * fold into their canonical keys. No product changes category.
     */
    fun normaliseCategory(raw: String): String = when (raw.trim()) {
        "سناكس" -> "snacks"
        "معلبات" -> "canned"
        "personal care" -> "personal"
        "", "other", "Other", "أخرى", "اخري", "أخري" -> "other"
        else -> raw.trim()
    }

    /**
     * Arabic/Latin search key: hamza/ya/ta-marbuta variants fold, diacritics
     * and tatweel drop, Latin lowercases, punctuation becomes space. Digits
     * stay Western. Matching is substring on the folded key — a search aid,
     * never a verdict.
     */
    fun searchKey(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch in '\u064B'..'\u0652' || ch == '\u0640' -> Unit // diacritics, tatweel
                ch == 'إ' || ch == 'أ' || ch == 'آ' || ch == 'ٱ' -> out.append('ا')
                ch == 'ة' -> out.append('ه')
                ch == 'ى' || ch == 'ئ' -> out.append('ي')
                ch == 'ؤ' -> out.append('و')
                ch.isLetterOrDigit() -> out.append(ch.lowercaseChar())
                else -> out.append(' ')
            }
        }
        return out.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun haystack(product: Product): String = searchKey(
        listOfNotNull(
            product.name, product.nameEn, product.brand, product.parent,
            product.gtin, product.aliases.joinToString(" "),
        ).joinToString(" ")
    )

    fun matchesQuery(product: Product, query: String): Boolean {
        val key = searchKey(query)
        if (key.isEmpty()) return true
        val digits = query.filter(Char::isDigit)
        if (digits.length >= 6 && product.gtin?.contains(digits) == true) return true
        return key.split(" ").all { token -> haystack(product).contains(token) }
    }

    /**
     * Filtered and clearly ordered (Ahmed, 2026-12-14: «ترتيب واضح» — the seed
     * order mixed categories and verdicts). Browsing: category in display order,
     * then «مقاطعة» before «مش في قائمة المقاطعة», then name. Searching: the
     * closest name first (exact, then prefix, then contains), then verdict, name.
     */
    /**
     * THE classification predicate: the chip's count, the list's filter, the
     * badge and the share card all read this one function. Two places had
     * their own reading of "no verdict" and the directory printed a number
     * next to a badge that counted something else (Muse, 2026-12-19, item 13:
     * «فلترا مش مقاطعة وباقي المنتجات مش على نفس شرط الباجد»).
     *
     * CLASS_UNCLASSIFIED ("unclassified") is the remainder: anything that is
     * neither listed nor reviewed — including a future pack's unknown label.
     * It is never a verdict, so nothing may render it as one.
     */
    fun matchesClassification(product: Product, classification: String): Boolean = when (classification) {
        CLASS_ALL -> true
        CLASS_LISTED -> product.classification == CLASS_LISTED
        CLASS_REVIEWED -> product.classification == CLASS_REVIEWED
        else -> product.classification != CLASS_LISTED && product.classification != CLASS_REVIEWED
    }

    /** The number on a chip: the same predicate the chip's filter selects with. */
    fun countFor(products: List<Product>, classification: String): Int =
        products.count { matchesClassification(it, classification) }

    fun filter(
        products: List<Product>,
        query: String,
        classification: String,
        category: String,
    ): List<Product> {
        val matched = products.filter { product ->
            matchesClassification(product, classification) &&
                (category == CATEGORY_ALL || normaliseCategory(product.category) == normaliseCategory(category)) &&
                matchesQuery(product, query)
        }
        val key = searchKey(query)
        fun verdictRank(product: Product) =
            if (product.classification == CLASS_LISTED) 0 else 1
        fun categoryRank(product: Product): Int {
            val index = CATEGORIES.indexOfFirst { it.first == normaliseCategory(product.category) }
            return if (index >= 0) index else CATEGORIES.size
        }
        fun relevanceRank(product: Product): Int {
            val name = searchKey(product.name)
            return when {
                name == key -> 0
                name.startsWith(key) -> 1
                name.contains(key) -> 2
                else -> 3
            }
        }
        return if (key.isEmpty()) {
            matched.sortedWith(
                compareBy(
                    { categoryRank(it) },
                    { verdictRank(it) },
                    { searchKey(it.name) },
                    { it.name },
                )
            )
        } else {
            matched.sortedWith(
                compareBy(
                    { relevanceRank(it) },
                    { verdictRank(it) },
                    { searchKey(it.name) },
                    { it.name },
                )
            )
        }
    }

    /** «مقاطعة» count to «مش في قائمة المقاطعة» count, for the filter chips. */
    fun classificationCounts(products: List<Product>): Pair<Int, Int> =
        products.count { it.classification == CLASS_LISTED } to
            products.count { it.classification == CLASS_REVIEWED }

    /** Categories actually present, in display order, with counts. */
    fun categoryCounts(products: List<Product>): List<Pair<String, Int>> {
        val counts = products.groupingBy { normaliseCategory(it.category) }.eachCount()
        val known = CATEGORIES.mapNotNull { (key, _) -> counts[key]?.let { key to it } }
        val unknown = counts.keys.filter { key -> CATEGORIES.none { it.first == key } }
            .sorted().map { it to (counts[it] ?: 0) }
        return known + unknown
    }

    /**
     * Category-level alternatives, ported verbatim from legacy
     * `src/data/categoryAlternatives.js` (name + ownership source).
     * Only five categories carry them; the rest honestly show none.
     */
    val CATEGORY_ALTERNATIVES: Map<String, List<ProductAlternative>> = mapOf(
        "drinks" to listOf(
            ProductAlternative("Juhayna", "https://english.mubasher.info/markets/EGX/stocks/JUFO/profile/", null),
            ProductAlternative("Safi", "https://www.nspo.com.eg/nspo/ar/safi.html", null),
            ProductAlternative("V7", "https://www.zawya.com/en/economy/north-africa/egypt-madbouly-inaugurates-factory-of-v7-owners-vitality-in-sadat-city-341519", null),
        ),
        "food" to listOf(
            ProductAlternative("Edita", "https://ir.edita.com.eg/en/share-corporate-information-overview", null),
            ProductAlternative("Domty", "https://albadeel.org/%d8%af%d9%88%d9%85%d8%aa%d9%89-domty/", null),
            ProductAlternative("Obour Land", "https://english.mubasher.info/markets/EGX/stocks/OLFI/profile/", null),
        ),
        "snacks" to listOf(
            ProductAlternative("Edita", "https://ir.edita.com.eg/en/share-corporate-information-overview", null),
            ProductAlternative("Abu Auf", "https://albadeel.org/%d8%a3%d8%a8%d9%88-%d8%b9%d9%88%d9%81-abu-auf/", null),
        ),
        "dairy" to listOf(
            ProductAlternative("Juhayna", "https://english.mubasher.info/markets/EGX/stocks/JUFO/profile/", null),
            ProductAlternative("Domty", "https://albadeel.org/%d8%af%d9%88%d9%85%d8%aa%d9%89-domty/", null),
            ProductAlternative("Dina Farms", "https://www.qalaaholdings.com/en/dina-farms", null),
        ),
        "cleaning" to listOf(
            ProductAlternative("Oxi", "https://www.armagroupeg.com/about-us/", null),
        ),
    )

    /** One labelled alternatives layer; the label is part of the contract. */
    data class AlternativesLayer(val label: String, val items: List<ProductAlternative>)

    const val INLINE_LABEL = "بدائل مذكورة في سجل المراجعة (مش تقييم حالي)"
    const val CATEGORY_LABEL = "بدائل من نفس التصنيف"

    /**
     * The two layers, in order, empty layers dropped. The category layer
     * only appears for listed products (legacy behaviour) and is always
     * labelled «بدائل من نفس التصنيف» — never as a direct alternative.
     */
    fun alternativesLayers(product: Product): List<AlternativesLayer> = buildList {
        if (product.alternatives.isNotEmpty()) {
            add(AlternativesLayer(INLINE_LABEL, product.alternatives))
        }
        if (product.classification == CLASS_LISTED) {
            CATEGORY_ALTERNATIVES[product.category]
                ?.takeIf { it.isNotEmpty() }
                ?.let { add(AlternativesLayer(CATEGORY_LABEL, it)) }
        }
    }
}
