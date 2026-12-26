package eg.rafeeq.app.products

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

import eg.rafeeq.app.core.AuthState
import eg.rafeeq.app.core.Http
import org.json.JSONObject

/**
 * «اقترح منتج أو تصحيح» — the web contract, verbatim
 * (`ProductsDirectory.jsx` suggest() + `server/_products.js` product_suggest):
 *
 *  - POST /api/account {action:"product_suggest", value:{name, source, gtin, productId}}
 *    with the signed-in user's Bearer token. The server requires a verified
 *    email and writes ONE radarQueue row with status "pending" — a suggestion
 *    is never a direct edit and never publishes itself; team review decides.
 *  - Validation mirrors the server so the user hears the problem here, not
 *    after a round trip: name 1..100, source an https URL ≤500 or a valid
 *    GTIN (one of the two is required), a typed GTIN must pass Mod-10.
 *  - Same product suggested twice in one day: the server answers 409
 *    (create-only digest), which reads as Already, not failure.
 */
object ProductSuggestLogic {

    data class Draft(val name: String, val source: String, val gtin: String, val productId: String = "", val reviewIntent: String? = null, val alternativeTo: String = "")

    /** Arabic problem line, or null when the draft may be sent. */
    fun problem(draft: Draft): String? {
        ProductReviewIntent.problem(draft.reviewIntent, draft.alternativeTo)?.let { return ProductsSearchAssistantChrome.tr(it) }
        val name = draft.name.trim()
        val source = draft.source.trim()
        val gtin = BarcodeLogic.clean(draft.gtin)
        if (name.isEmpty()) return ProductsSearchAssistantChrome.tr("اكتب اسم المنتج.")
        if (name.length > 100) return ProductsSearchAssistantChrome.tr("اسم المنتج طويل زيادة، اختصره.")
        if (gtin.isNotEmpty() && !BarcodeLogic.mod10Valid(gtin)) {
            return ProductsSearchAssistantChrome.tr("رقم التحقق في الباركود مش مظبوط — راجع الأرقام وحاول تاني.")
        }
        if (source.isNotEmpty() && (!source.startsWith("https://") || source.length > 500)) {
            return ProductsSearchAssistantChrome.tr("رابط المصدر لازم يبدأ بـ https ويكون رابط صفحة المنتج.")
        }
        if (source.isEmpty() && gtin.isEmpty()) {
            return ProductsSearchAssistantChrome.tr("اكتب رابط مصدر HTTPS أو باركود صحيح عشان نقدر نراجع الاقتراح.")
        }
        return null
    }

    fun body(draft: Draft): JSONObject = JSONObject()
        .put("action", "product_suggest")
        .put(
            "value", JSONObject()
                .put("name", draft.name.trim())
                .put("source", draft.source.trim())
                .put("gtin", BarcodeLogic.clean(draft.gtin))
                .put("productId", draft.productId)
                .apply {
                    draft.reviewIntent?.let { put("reviewIntent", it) }
                    if (draft.reviewIntent == "alternative") put("alternativeTo", draft.alternativeTo.trim())
                },
        )
}

interface ProductSuggester {
    enum class Outcome { Sent, Already, SignIn, Invalid, Failed }

    suspend fun suggest(draft: ProductSuggestLogic.Draft): Outcome
}

class HttpProductSuggester(
    private val http: Http,
    private val auth: AuthState,
) : ProductSuggester {

    override suspend fun suggest(draft: ProductSuggestLogic.Draft): ProductSuggester.Outcome {
        if (ProductSuggestLogic.problem(draft) != null) return ProductSuggester.Outcome.Invalid
        // The queue takes a real, verified account (server: emailVerified);
        // a guest hears that plainly instead of a send that goes nowhere.
        val user = auth.user
        if (user?.uid.isNullOrBlank() || user?.email.isNullOrBlank()) {
            return ProductSuggester.Outcome.SignIn
        }
        val token = auth.idToken()
        if (token.isNullOrBlank()) return ProductSuggester.Outcome.SignIn
        val result = try {
            http.postJson(
                "/api/account", ProductSuggestLogic.body(draft),
                mapOf("Authorization" to "Bearer $token"),
            )
        } catch (e: Exception) {
            null
        } ?: return ProductSuggester.Outcome.Failed
        return when {
            result.optBoolean("ok", false) -> ProductSuggester.Outcome.Sent
            // 409 from the create-only digest: already in today's queue.
            result.optString("error", "").contains("متسجل") -> ProductSuggester.Outcome.Already
            result.optString("error", "").contains("سجّل الدخول") -> ProductSuggester.Outcome.SignIn
            else -> ProductSuggester.Outcome.Failed
        }
    }
}
