package eg.rafeeq.app.suggestions

import android.content.Context
import eg.rafeeq.app.core.AppServices

/**
 * One place that decides which of the queue's backends this build actually has.
 *
 * The suggestion row needs the Firestore SDK, and the app only carries a Firebase config in the builds that ship
 * one (the same guard the transit lane and the product sheet use). A build without it gets a null sender, and the
 * sheet says the queue is unavailable instead of showing a button that goes nowhere. The barcode report goes over
 * the app's own HTTP seam, so it is always wired; it answers "sign in first" on its own when there is no account.
 */
class SuggestionWiring(
    val sender: SuggestionSender?,
    val source: MySuggestionSource?,
    val barcodeSender: BarcodeMissSender,
    val sentCodes: SentCodeStore?,
) {
    companion object {
        fun of(services: AppServices, context: Context): SuggestionWiring {
            val hasFirebase = runCatching {
                com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()
            }.getOrDefault(false)
            val firestore = if (!hasFirebase) null else runCatching {
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
            }.getOrNull()
            val version = runCatching { eg.rafeeq.app.BuildConfig.VERSION_NAME }.getOrDefault("")
            return SuggestionWiring(
                sender = firestore?.let { FirestoreSuggestionSender(it, services.auth, version) },
                source = firestore?.let { FirestoreMySuggestions(it, services.auth) },
                barcodeSender = HttpBarcodeMissSender(services.http, services.auth),
                sentCodes = runCatching { SentCodeStore.of(context) }.getOrNull(),
            )
        }
    }
}
