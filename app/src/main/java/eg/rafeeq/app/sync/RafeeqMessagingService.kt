package eg.rafeeq.app.sync

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import eg.rafeeq.app.R
import eg.rafeeq.app.notif.NotifChannels

/**
 * Receives the pushes the dashboard and the backend send (Muse #8, 21 Dec; wired 22 Dec after Ahmed reported
 * «مش بلاقي أي إشعارات من التطبيق خالص»).
 *
 * Why this class is what was missing: `firestore.rules` allows a write to `/fcmTokens/{uid}` only for that
 * signed-in uid, and `api/notify.js` reads `/fcmTokens/{uid}`. The client half in [FcmTokenSync] used to write
 * only `users/{uid}/sync/meta`, so the sender never saw a token, and nothing in the manifest received a message
 * even when one was sent. This service is the receiver, and it also re-mirrors the token when FCM rotates it.
 *
 * Every path degrades to a no-op rather than a crash: no Firebase config (a checkout without
 * google-services.json), no signed-in user, or notifications denied on Android 13+.
 */
class RafeeqMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        // The same document the sender reads, written only while someone is signed in - the rules allow nothing
        // else, and a token with no uid has no owner to send to.
        runCatching {
            val uid = FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() } ?: return@runCatching
            FirebaseFirestore.getInstance()
                .collection("fcmTokens")
                .document(uid)
                .set(
                    hashMapOf<String, Any?>(
                        "token" to token,
                        "uid" to uid,
                        "platform" to "android",
                        "updatedAt" to System.currentTimeMillis(),
                    ),
                    SetOptions.merge(),
                )
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        // A notification payload carries title/body; a data-only payload carries them in `data`. Both are read,
        // and a message with no title at all is not shown (an empty banner tells nobody anything).
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"] ?: ""
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching { NotifChannels.ensureOnce(applicationContext) }
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        // Rafeeq's general channel with the phone's default tone - not a prayer channel: a dashboard message
        // must not arrive with the adhan sound. The prayer channels keep their own sound for prayer times only.
        val channelId = NotifChannels.TONES.firstOrNull()?.third ?: NotifChannels.GENERAL_SILENT_CHANNEL
        val notif = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_rafeeq)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .apply { if (open != null) setContentIntent(open) }
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notif)
    }
}
