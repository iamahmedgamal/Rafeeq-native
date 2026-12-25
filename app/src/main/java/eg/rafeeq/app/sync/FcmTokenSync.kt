package eg.rafeeq.app.sync

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

/**
 * The FCM client half — token only.
 *
 * Verdict (see SYNC.md): adding the client is SAFE on a clean checkout without
 * google-services.json. `firebase-messaging-ktx` is a plain Maven artifact resolved
 * through the firebase-bom; nothing about it needs the google-services plugin, which
 * the build already applies only when the file exists. At runtime every call here
 * is guarded by `FirebaseApp.getApps(context).isNotEmpty()` — the same guard
 * MainActivity already uses for auth and entitlements — so without a Firebase
 * config this is a silent no-op instead of a crash.
 *
 * What this does: fetches the device's FCM registration token (when signed in and
 * configured) and stores it in fcmTokens/{uid}, the collection read by api/notify.js.
 * User sync's users/{uid}/sync/meta is the document-stamp index, not a token store.
 * The receiver mirrors rotations via RafeeqMessagingService.
 */
object FcmTokenSync {

    /** Best-effort: true only when a token was fetched and stored. Never throws. */
    suspend fun refreshAndUpload(context: Context, backend: SyncBackend): Boolean {
        if (!backend.available) return false
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) return false
            val token = FirebaseMessaging.getInstance().token.await()
            if (token.isNullOrBlank()) return false
            val now = System.currentTimeMillis()
            val uid = backend.currentUid ?: return false
            // The sender reads fcmTokens/{uid}; never overwrite the SyncDocs.META stamp index during token refresh.
            runCatching {
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("fcmTokens")
                    .document(uid)
                    .set(
                        hashMapOf<String, Any?>(
                            "token" to token,
                            "uid" to uid,
                            "platform" to "android",
                            "updatedAt" to now,
                        ),
                        com.google.firebase.firestore.SetOptions.merge(),
                    )
                    .await()
            }.isSuccess
        } catch (e: Exception) {
            false
        }
    }
}
