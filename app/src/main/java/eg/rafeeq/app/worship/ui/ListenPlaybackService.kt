package eg.rafeeq.app.worship.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.widget.RadioWidgetProvider

/**
 * Background playback for the radio and the surah player (audit, 16 Dec).
 *
 * Playback used to live in the listen screen's composition: leaving the tab
 * stopped the stream, and there was no notification to control it from, so
 * "background radio" did not exist. The player now lives in [ListenPlayback]
 * (application scope), this foreground service (mediaPlayback type, the
 * permission the manifest already declares) keeps the process alive with a
 * visible row and a stop action, and the screen only observes/controls it.
 * Returning to the screen shows the true playing state instead of claiming
 * silence while audio runs.
 */
object ListenPlayback {
    @Volatile var player: MediaListenPlayer? = null
        private set
    @Volatile var title: String = ""
        private set
    @Volatile var isRadio: Boolean = false
        private set

    @Synchronized
    fun obtain(context: Context): MediaListenPlayer =
        player ?: MediaListenPlayer(context.applicationContext).also { player = it }

    fun mark(title: String, radio: Boolean) {
        this.title = title
        this.isRadio = radio
    }

    fun clear() {
        title = ""
        isRadio = false
    }

    val playing: Boolean get() = player?.playing == true
}

class ListenPlaybackService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                ListenPlayback.player?.stop()
                ListenPlayback.clear()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                // The Quran widget shows the same player: a stop from the notification or the
                // screen must reach it, or the card keeps claiming audio that has ended.
                RadioWidgetProvider.refreshAll(this)
            }
            else -> {
                ensureChannel()
                val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotEmpty() }
                    ?: ListenPlayback.title.ifEmpty { WorshipChrome.tr("رفيق") }
                val notification = notification(title)
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(FGS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(FGS_ID, notification)
                }
                RadioWidgetProvider.refreshAll(this)
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, WorshipChrome.tr("التشغيل"), NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun notification(title: String): Notification {
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, ListenPlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 1, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(WorshipChrome.tr("بيتشغّل دلوقتي"))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, WorshipChrome.tr("إيقاف"), stop).build())
            .build()
    }

    companion object {
        private const val CHANNEL = "rafeeq_listen_playing_v1"
        private const val FGS_ID = 9917
        private const val ACTION_STOP = "eg.rafeeq.app.listen.STOP"
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, title: String) {
            val intent = Intent(context, ListenPlaybackService::class.java).putExtra(EXTRA_TITLE, title)
            try {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (_: Exception) {
                // Foreground start refused (background restrictions): audio
                // still plays while the app is open; never crash for it.
            }
        }

        fun stop(context: Context) {
            try {
                context.startService(
                    Intent(context, ListenPlaybackService::class.java).setAction(ACTION_STOP)
                )
            } catch (_: Exception) {
                context.stopService(Intent(context, ListenPlaybackService::class.java))
            }
        }
    }
}
