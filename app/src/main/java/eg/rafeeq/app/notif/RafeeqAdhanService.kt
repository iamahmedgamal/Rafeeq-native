package eg.rafeeq.app.notif

import eg.rafeeq.app.i18n.NotificationsChrome
import eg.rafeeq.app.i18n.WorshipChrome
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import eg.rafeeq.app.R

/**
 * Plays a recorded adhan at prayer time, in the foreground, with a stop
 * button — the React RafeeqAudioService, ported to the native shape.
 *
 * - The service starts in the foreground BEFORE any audio: the notification
 *   is the visible "an adhan is playing" row and carries the «إيقاف» action,
 *   so the user can stop a 3-minute recording without opening the app.
 * - The recording plays on the alarm stream (`USAGE_ALARM`): it is heard
 *   the way a clock alarm is, not as media, and it is not silenced by a
 *   "media volume down" pocket. The notification itself makes no sound —
 *   the adhan is the sound.
 * - When the adhan ends, the after-adhan dua plays (only when its file is
 *   bundled), then the service stops itself and the notification goes away.
 * - `START_NOT_STICKY`: if the system kills the service mid-adhan it does
 *   NOT restart it — a recording restarting minutes later, out of time, is
 *   worse than stopping. The playing notification is the prayer alert while
 *   it runs; if the service is killed, that row goes with it (the user has
 *   already heard the adhan itself, which is the alert).
 * - The recording is resolved by NAME at play time (`getIdentifier`), never
 *   by an R.raw reference: this file compiles with no .ogg file in the
 *   tree, and a build without the files can never reach a play call — the
 *   receiver checks the lookup before it starts the service, and the
 *   service checks it again before it plays.
 */
class RafeeqAdhanService : Service() {

    private var player: MediaPlayer? = null
    private var afterRawName: String? = null
    /** The start intent, kept for the failure path: playNamed runs outside onStartCommand. */
    private var startIntent: Intent? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> finish()
            ACTION_PLAY -> startAdhan(intent)
            // A stray start with no action plays nothing, and must not sit running without a foreground.
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startAdhan(intent: Intent) {
        // A service started by an alarm is a fresh process: nothing has loaded the saved language yet.
        NotificationsChrome.syncLang(this)
        // One player for all audio (Muse, 22 Dec): the adhan interrupts listening, stops it and removes its
        // row. It is not resumed afterwards - whether the recitation comes back on its own is Ahmed's call
        // and is still open, so nothing resumes it here.
        runCatching { eg.rafeeq.app.worship.ui.ListenPlayback.stopAll() }
        runCatching { eg.rafeeq.app.worship.ui.ListenPlayback.stopExternal() }
        releasePlayer()
        startIntent = intent
        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotEmpty() }
            ?: PrayerScheduler.adhanTitle(PrayerScheduler.prayerLabel(intent.getStringExtra(AdhanAlarmReceiver.EXTRA_PRAYER)))
        val soundLabel = intent.getStringExtra(EXTRA_SOUND_LABEL)?.takeIf { it.isNotEmpty() } ?: eg.rafeeq.app.i18n.NotificationsChrome.trIn(this, "الأذان")
        // Foreground FIRST, before any branch can leave (Gemini review, 23 Dec): the receiver starts this with
        // startForegroundService on API 26+, and a service that finishes without calling startForeground within
        // the window throws ForegroundServiceDidNotStartInTimeException. The two early exits below used to skip it.
        NotifChannels.ensure(this)
        startForeground(FGS_ID, playingNotification(title, soundLabel))
        val rawName = intent.getStringExtra(EXTRA_RAW)?.takeIf { it.isNotEmpty() }
            ?: run { postPlainAndFinish(intent); return }
        // The recording can go missing between scheduling and firing (a cleared cache, a file the build never
        // carried). Finishing here without a word is what made a prayer arrive as nothing at all - the plain
        // notification now posts first, so the prayer is still announced.
        if (!AdhanAudioStore.isAvailable(this, rawName)) { postPlainAndFinish(intent); return }
        afterRawName = intent.getStringExtra(EXTRA_AFTER)?.takeIf { it.isNotEmpty() }
        playNamed(rawName, onEnd = { onAdhanEnded(title) })
    }

    /**
     * Posts the ordinary prayer notification and ends the service.
     *
     * Three paths reach here - no recording name, a recording that is not on the device, and a playback
     * that threw - and all three used to call finish() alone. A person then got no sound, no notification
     * and no explanation for a prayer they were waiting on.
     */
    private fun postPlainAndFinish(intent: Intent) {
        runCatching {
            val id = intent.getIntExtra(AdhanAlarmReceiver.EXTRA_ID, 0)
            val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotEmpty() }
                ?: PrayerScheduler.adhanTitle(PrayerScheduler.prayerLabel(intent.getStringExtra(AdhanAlarmReceiver.EXTRA_PRAYER)))
            val channel = intent.getStringExtra(AdhanAlarmReceiver.EXTRA_CHANNEL)
                ?.takeIf { it.isNotEmpty() }
                ?: NotifChannels.PRAYERS.first().third
            // The advice line travels with the title: an alert that fell back to the plain notification must read
            // the same as one that did not.
            val body = intent.getStringExtra(EXTRA_BODY) ?: ""
            NotifReceiver.post(this, id, title, channel, body)
        }
        finish()
    }

    /** The adhan ended: the dua after it, when bundled — otherwise stop. */
    private fun onAdhanEnded(title: String) {
        val duaName = afterRawName?.takeIf { it.isNotEmpty() && AdhanAudioStore.isAvailable(this, it) }
        afterRawName = null
        if (duaName == null) { finish(); return }
        // The row now says what is actually playing.
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.notify(FGS_ID, playingNotification(title, eg.rafeeq.app.i18n.NotificationsChrome.trIn(this, "دعاء بعد الأذان")))
        } catch (e: Exception) { }
        playNamed(duaName, onEnd = { finish() })
    }

    /** Plays a recording by name: the downloaded file when present, else the bundled raw resource. */
    private fun playNamed(rawName: String, onEnd: () -> Unit) {
        releasePlayer()
        val mp = MediaPlayer()
        player = mp
        try {
            // The screen is off at Fajr: the processor stays awake until the adhan, and the dua after it, are done.
            mp.setWakeMode(applicationContext, android.os.PowerManager.PARTIAL_WAKE_LOCK)
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .build()
            )
            val local = AdhanAudioStore.file(this, rawName)
            if (AdhanAudioStore.isReady(this, rawName)) mp.setDataSource(local.absolutePath)
            else {
                val resId = resources.getIdentifier(rawName, "raw", packageName)
                mp.setDataSource(this, Uri.parse("android.resource://$packageName/$resId"))
            }
            mp.setOnCompletionListener { if (player === mp) onEnd() }
            mp.setOnErrorListener { _, _, _ ->
                // A recording that will not play is still a prayer that has come in (main, 25 Dec): this callback
                // used to end the service with nothing posted, so a corrupt or unsupported file meant no sound AND no
                // notification - the one outcome nobody can read. Same fallback as the exception path below, and the
                // same notification id, so a second post replaces rather than duplicates.
                if (player === mp) startIntent?.let { postPlainAndFinish(it) } ?: finish()
                true
            }
            mp.prepare()
            mp.start()
        } catch (e: Exception) {
            android.util.Log.w("RafeeqAdhan", "could not play adhan $rawName", e)
            // Same rule as the missing file: a failed playback is still a prayer that has come in, so the
            // plain notification posts before the service ends. Silence is the one outcome nobody can read.
            // startIntent, not `intent`: this function runs from the MediaPlayer callback, outside onStartCommand.
            startIntent?.let { postPlainAndFinish(it) } ?: finish()
        }
    }

    private fun playingNotification(title: String, text: String): Notification {
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, RafeeqAdhanService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE)
        }
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, NotifChannels.ADHAN_PLAYING_CHANNEL)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        b.setSmallIcon(R.drawable.ic_stat_rafeeq)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, eg.rafeeq.app.i18n.NotificationsChrome.trIn(this, "إيقاف"), stop).build())
        if (open != null) b.setContentIntent(open)
        return b.build()
    }

    /** Stops any playback, removes the playing notification, and ends the service. */
    private fun finish() {
        releasePlayer()
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (e: Exception) { }
        // A stop can land on an instance that never went foreground (the row was reposted for
        // the dua, or this start only carried ACTION_STOP): cancel by id so no «بيتشغّل» row stays.
        runCatching {
            (getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(FGS_ID)
        }
        stopSelf()
    }

    private fun releasePlayer() {
        val mp = player
        player = null
        if (mp == null) return
        try { if (mp.isPlaying) mp.stop() } catch (e: Exception) { }
        try { mp.release() } catch (e: Exception) { }
    }

    override fun onDestroy() {
        releasePlayer()
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (e: Exception) { }
        runCatching {
            (getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(FGS_ID)
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "eg.rafeeq.app.notif.action.PLAY_ADHAN"
        const val ACTION_STOP = "eg.rafeeq.app.notif.action.STOP_ADHAN"
        const val EXTRA_RAW = "raw_name"
        const val EXTRA_AFTER = "after_dua_raw_name"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_SOUND_LABEL = "sound_label"
        const val EXTRA_PRAYER = "prayer"

        /** One playing notification at a time: a second prayer stops the first one's row rather than stacking. */
        const val FGS_ID = 9699
    }
}
