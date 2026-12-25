package eg.rafeeq.app.products

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

/**
 * Barcode lookup — batch 3 pure logic (no Android, unit-tested).
 *
 * Truth rules, same as the directory: a code found in the catalogue opens
 * that product's sourced record; a code not found is «معندناش معلومات
 * كفاية» — never a verdict, never a clean bill. An invalid check digit is
 * a typing/scanning error message, not a product statement.
 *
 * Catalogue shape (validated on the bundled pack): 363/375 items carry a
 * GTIN, lengths 14 (234) and 13 (129), every one Mod-10 valid, 328 with
 * the Egyptian GS1 prefix 622 once leading zeros drop.
 */
object BarcodeLogic {

    /** Outcome of one manual/scan lookup. */
    sealed interface Lookup {
        data class Found(val product: Product) : Lookup
        /** Valid code, not in the catalogue: honest no-verdict state. */
        data class Unknown(val code: String) : Lookup
        /** Not a usable GTIN at all (length or check digit). */
        data class Invalid(val reason: String) : Lookup
    }

    /**
     * Digits only, Western out. Arabic-Indic digits a user may type are
     * folded to Western (display rule: Western digits everywhere except
     * Mushaf text); spaces/dashes from a printed label drop.
     */
    fun clean(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '0'..'9' -> out.append(ch)
                in '٠'..'٩' -> out.append('0' + (ch - '٠'))
                in '۰'..'۹' -> out.append('0' + (ch - '۰'))
                else -> Unit
            }
        }
        return out.toString()
    }

    /** GTIN lengths a retail barcode can carry: EAN-8/UPC-A/EAN-13/GTIN-14. */
    fun hasUsableLength(code: String): Boolean = code.length in intArrayOf(8, 12, 13, 14)

    /**
     * GS1 Mod-10 check digit. Weights alternate 3/1 from the digit left of
     * the check digit, so one rule covers 8/12/13/14 lengths.
     */
    /**
     * A decoded payload → the product code it carries, or null when it is not one.
     *
     * This is the whole rule that separates a product barcode from everything else a camera can read (main,
     * 21 Dec 2026). It used to be applied as a filter on every scan, which silently threw away every QR payload:
     * a link or a line of text is not digits, so it never survived [clean], and the screen showed nothing. Now a
     * GTIN takes the product path and anything else is returned as its own text for the screen to show.
     */
    fun gtinOrNull(raw: String?): String? {
        // A QR URL or arbitrary text may contain a valid GTIN as a substring. It is still text.
        return formattedDigitsOrNull(raw)?.takeIf { mod10Valid(it) }
    }

    fun formattedDigitsOrNull(raw: String?): String? =
        if (containsOnlyBarcodeChars(raw)) clean(raw).takeIf { it.isNotEmpty() } else null

    private fun containsOnlyBarcodeChars(raw: String?): Boolean =
        !raw.isNullOrBlank() && raw.all { it in '0'..'9' || it in '٠'..'٩' || it in '۰'..'۹' || it.isWhitespace() || it == '-' }

    fun mod10Valid(code: String): Boolean {
        if (!hasUsableLength(code) || !code.all { it in '0'..'9' } || code.all { it == '0' }) return false
        var sum = 0
        for (i in 0 until code.length - 1) {
            val digit = code[i] - '0'
            val fromRight = code.length - 1 - i
            sum += if (fromRight % 2 == 1) digit * 3 else digit
        }
        return (10 - sum % 10) % 10 == code.last() - '0'
    }

    /**
     * Canonical comparison form: GTIN-14, zero-padded left. A UPC-A scan
     * (12) and its EAN-13/GTIN-14 catalogue row are the same product;
     * padding both sides makes them meet without guessing.
     */
    fun canonical(code: String): String = code.padStart(14, '0')

    fun lookup(products: List<Product>, raw: String?): Lookup {
        // Manual entry must obey exactly the scanner's identity rule. A URL or invoice
        // reference containing a valid GTIN as a substring is not that product.
        val code = clean(raw)
        if (!containsOnlyBarcodeChars(raw) || !hasUsableLength(code)) {
            return Lookup.Invalid("الباركود لازم يكون 8 أو 12 أو 13 أو 14 رقم.")
        }
        if (!mod10Valid(code)) {
            return Lookup.Invalid("رقم التحقق في الباركود مش مظبوط — راجع الأرقام وحاول تاني.")
        }
        val wanted = canonical(code)
        // More than one row for the same identity is an ambiguous catalogue error,
        // not permission to choose whichever verdict happens to come first.
        val hit = products.singleOrNull { product ->
            gtinOrNull(product.gtin)?.let(::canonical) == wanted
        }
        return if (hit != null) Lookup.Found(hit) else Lookup.Unknown(code)
    }

    /**
     * GS1 prefix hint, only where the bundled data documents it: 622 is
     * Egypt's GS1 prefix (328 catalogue rows). A prefix says where the
     * barcode was registered, NOT where the product was made — the copy
     * says exactly that, and unknown prefixes print nothing.
     */
    fun gs1Hint(code: String): String? {
        val bare = clean(code).trimStart('0')
        return if (bare.startsWith("622")) {
            "بادئة الباركود 622 مسجلة لمصر — دي بلد تسجيل الباركود، مش بالضرورة بلد التصنيع."
        } else null
    }

    /** Unknown-state copy: no verdict, and what the user can do next. */
    const val UNKNOWN_TITLE = "معندناش معلومات كفاية عن المنتج ده"
    val UNKNOWN_BODY =
        // One factual sentence: the code has no record here. No «مش معناه» hedge and no «غير مؤكد» (main, 20 Dec).
        ProductsSearchAssistantChrome.tr("الباركود ده مش موجود في الدليل لسه — مفيش سجل موثق عندنا عنه.")
    const val UNKNOWN_REPORT_BUTTON = "بلّغ عن الباركود ده للمراجعة"
    const val UNKNOWN_NAME_LABEL = "اسم المنتج زي ما هو مكتوب (اختياري)"
    const val SCAN_BUTTON = "امسح الباركود بالكاميرا"
    const val MANUAL_LABEL = "أو اكتب أرقام الباركود"
    const val MANUAL_BUTTON = "ابحث بالباركود"

    /**
     * Camera permission rationale, shown before the system prompt and
     * again if denied. Manual entry is always available — the camera is
     * a shortcut, never a gate.
     */
    val CAMERA_RATIONALE =
        ProductsSearchAssistantChrome.tr("رفيق بيستخدم الكاميرا لمسح الباركود بس. الصورة ما بتتخزنش وما ") +
            ProductsSearchAssistantChrome.tr("بتطلعش من جهازك. ولو مش عايز تفعّل الكاميرا، اكتب أرقام ") +
            ProductsSearchAssistantChrome.tr("الباركود بإيدك وهتوصل لنفس النتيجة.")
    val CAMERA_DENIED =
        ProductsSearchAssistantChrome.tr("الكاميرا مش مفعّلة. اكتب أرقام الباركود بإيدك، أو فعّل إذن ") +
            ProductsSearchAssistantChrome.tr("الكاميرا من إعدادات التطبيق لو حابب تمسح.")
}
