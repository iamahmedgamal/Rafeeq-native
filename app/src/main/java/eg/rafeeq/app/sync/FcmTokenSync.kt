package eg.rafeeq.app.sync

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import eg.rafeeq.app.expenses.Json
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
 * configured) and stores it in `users/{uid}/sync/meta` (`fcmToken`,
 * `fcmTokenUpdatedAt`), where a future push sender can read it. What it does NOT
 * do: no `FirebaseMessagingService`, no message handling, no notification display —
 * there is no push sender anywhere in the app yet, so a token alone sends nothing.
 * Receiving pushes is a follow-up (service + channels + the sender side).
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
            val payload = Json.write(
                linkedMapOf<String, Any?>(
                    "fcmToken" to token,
                    "fcmTokenUpdatedAt" to now
                )
            )
            val uid = backend.currentUid ?: return false
            // Mirror to fcmTokens/{uid} (Muse #8, 22 Dec): firestore.rules allows a write there only for that
            // signed-in uid and api/notify.js reads exactly that document. Without this the sender never saw a
            // token - the client was writing users/{uid}/sync/meta only, which nothing sends from.
            // Awaited and counted (build review, 25 Dec): the task was fired inside runCatching and never waited
            // on, so a write that failed - rules, offline, no document - left this function returning true while
            // the sender had no token for this account. The answer now includes the mirror, not just the meta upload.
            val mirrored = runCatching {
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
            backend.upload(SyncDocs.META, SyncEnvelope(updatedAt = now, payload = payload), uid) && mirrored
        } catch (e: Exception) {
            false
        }
    }
}
