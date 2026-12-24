package eg.rafeeq.app.products

import android.content.Context
import eg.rafeeq.app.core.AuthState
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * «المعلومات اتغيرت؟» change report — the legacy backend contract,
 * verbatim (`src/utils/barcodeMiss.js` + `productRights.js`):
 *
 *  - Firestore `barcodeMisses`, document id = SHA-256 hex of the barcode,
 *    payload `{gtin, ts: serverTimestamp}` and nothing about the person — no
 *    uid, no device id, and since 24 Dec no product name either (the legacy
 *    contract carried `name?`; the barcode alone identifies the product).
 *    Create-only in firestore.rules, so
 *    every device reporting the same code writes the same one document;
 *    a permission-denied answer means it already exists = success.
 *  - The queue only takes a real account: an anonymous/no-email session
 *    gets [Outcome.SignIn], never a claim the report went anywhere.
 *  - Device cap: 5 change reports a day (`rfq_chg_rep`), taken before
 *    sending, plus a remembered-sent list (`rfq_bc_miss_sent`, cap 200)
 *    so the same code is never re-sent from this device.
 *
 * Wired by the products screen only when the app has a Firebase config
 * (same guard as the transit lane); without one the sheet shows the
 * honest unavailable line instead of a dead button.
 */
interface ProductReporter {
    enum class Outcome { Sent, Already, SignIn, Limit, Failed }

    /** Null target (no usable barcode) is the caller's no-button case. */
    suspend fun report(target: ProductSheetLogic.ReportTarget): Outcome
}

class FirestoreProductReporter(
    context: Context,
    private val firestore: com.google.firebase.firestore.FirebaseFirestore,
    private val auth: AuthState,
) : ProductReporter {

    // Sealed: a report is the person's own words. SealedPrefs keeps the interface, so nothing else moves.
    private val prefs = eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS)

    override suspend fun report(
        target: ProductSheetLogic.ReportTarget,
    ): ProductReporter.Outcome {
        if (target.code in sentCodes()) return ProductReporter.Outcome.Already
        val user = auth.user
        if (user?.uid.isNullOrBlank() || user?.email.isNullOrBlank()) {
            return ProductReporter.Outcome.SignIn
        }
        val (allowed, next) = ProductSheetLogic.takeReportSlot(
            capState(), LocalDate.now().toString(),
        )
        if (!allowed) return ProductReporter.Outcome.Limit
        saveCapState(next)
        // The barcode and the time of the report, and nothing else (main, 24 Dec). The product name used to ride
        // along, and the question that settles it is not where the name came from but what we need it for: the
        // barcode alone already says which product is missing from the catalogue, so the name adds nothing we use
        // and it is one more thing leaving a person's phone. The in-app privacy sentence and the published policy
        // both have to describe this payload exactly, so a field added here is a field added in three places.
        val payload = buildMap<String, Any> {
            put("gtin", target.code)
            put(
                "ts",
                com.google.firebase.firestore.FieldValue.serverTimestamp(),
            )
        }
        return try {
            firestore.collection("barcodeMisses")
                .document(ProductSheetLogic.reportDocId(target.code))
                .set(payload).await()
            rememberSent(target.code)
            ProductReporter.Outcome.Sent
        } catch (e: Exception) {
            // Create-only rule: an existing document is a success, the
            // report is already in the queue from another device.
            val denied = (e as? com.google.firebase.firestore
                .FirebaseFirestoreException)?.code ==
                com.google.firebase.firestore.FirebaseFirestoreException
                    .Code.PERMISSION_DENIED
            if (denied) {
                rememberSent(target.code)
                ProductReporter.Outcome.Already
            } else {
                ProductReporter.Outcome.Failed
            }
        }
    }

    private fun sentCodes(): List<String> = runCatching {
        val array = JSONArray(prefs.getString(KEY_SENT, "[]"))
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                array.optString(i).takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
    }.getOrDefault(emptyList())

    private fun rememberSent(code: String) {
        val next = (sentCodes().filter { it != code } + code)
            .takeLast(MAX_REMEMBERED)
        prefs.putString(KEY_SENT, JSONArray(next).toString())
    }

    private fun capState(): ProductSheetLogic.ReportCapState? = runCatching {
        val json = JSONObject(prefs.getString(KEY_CAP, "null"))
        ProductSheetLogic.ReportCapState(
            json.optString("day"), json.optInt("n", 0),
        ).takeIf { it.day.isNotEmpty() }
    }.getOrNull()

    private fun saveCapState(state: ProductSheetLogic.ReportCapState) {
        prefs.putString(
            KEY_CAP,
            JSONObject().put("day", state.day).put("n", state.count).toString(),
        )
    }

    private companion object {
        const val PREFS = "rafeeq_products"
        const val KEY_SENT = "rfq_bc_miss_sent"
        const val KEY_CAP = "rfq_chg_rep"
        const val MAX_REMEMBERED = 200
    }
}
