package eg.rafeeq.app.worship.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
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
 * visible row, and the screen only observes/controls it.
 *
 * 22 Dec, Muse's decision: the row is a real media notification, not a plain
 * one. A [MediaSession] carries the playback state (position included, so the
 * system's own progress moves), [Notification.MediaStyle] draws the artwork
 * and the transport buttons, and the middle button is a true pause: the
 * MediaPlayer instance and its position stay, so «تشغيل» resumes the same
 * recitation where it stopped instead of starting the surah over.
 */
object ListenPlayback {
    @Volatile var player: MediaListenPlayer? = null
        private set
    @Volatile var title: String = ""
        private set
    @Volatile var isRadio: Boolean = false
        private set

    /** Kept so a stop that starts outside a screen (a terminal player event, another player
     *  taking over) can still reach the service and remove its row. */
    @Volatile var appContext: Context? = null
        private set

    /**
     * Every other sounding thing in the app (the Mushaf queue, the timed surah, the ayah
     * engine, a sound preview) registers its stop here, keyed by itself so a dead screen's
     * player is forgotten with it. One player only (Ahmed, 22 Dec): a second play stops the
     * first, whichever pair it is — not only radio-versus-adhan.
     */
    private val externalStoppers =
        java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, () -> Unit>())

    fun registerExternalStopper(owner: Any, stop: () -> Unit) {
        externalStoppers[owner] = stop
    }

    fun stopExternal(except: Any? = null) {
        val stops = synchronized(externalStoppers) {
            externalStoppers.entries.filter { it.key !== except }.map { it.value }
        }
        stops.forEach { runCatching(it) }
    }

    fun noteContext(context: Context) {
        appContext = context.applicationContext
    }

    @Synchronized
    fun obtain(context: Context): MediaListenPlayer {
        appContext = context.applicationContext
        return player ?: MediaListenPlayer(context.applicationContext).also { player = it }
    }

    /**
     * The one stop every path goes through: the sound, the claimed state and the row all go
     * together, so nothing is left saying «بيتشغّل دلوقتي» over silence. A player that is
     * about to sound (Mushaf, ayah, preview) calls this first; so does the listen player
     * itself when a stream ends, errors, times out or loses focus.
     */
    fun stopAll() {
        player?.stop()
        clear()
        appContext?.let { ListenPlaybackService.stop(it) }
    }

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

    private var session: MediaSession? = null
    private var observedPlayer: MediaListenPlayer? = null
    private val timelineChanged: () -> Unit = {
        if (ListenPlayback.title.isNotBlank()) {
            publish(if (ListenPlayback.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED)
        }
    }

    private fun bindTimeline() {
        val player = ListenPlayback.player
        if (observedPlayer !== player) {
            unbindTimeline()
            observedPlayer = player
        }
        player?.onTimelineChanged = timelineChanged
    }

    private fun unbindTimeline() {
        val player = observedPlayer
        if (player != null && player.onTimelineChanged === timelineChanged) player.onTimelineChanged = null
        observedPlayer = null
    }

    /**
     * The session is what makes the row a media row: without it the system draws a notification that
     * Bluetooth, the lock screen and the headphones' pause button cannot reach.
     */
    override fun onCreate() {
        super.onCreate()
        val s = MediaSession(this, "RafeeqListen")
        s.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { resumeFromSystem() }
            override fun onPause() { pauseFromSystem() }
            override fun onStop() { stopEverything() }
            override fun onSeekTo(pos: Long) {
                if (ListenPlayback.isRadio) return
                val player = ListenPlayback.player ?: return
                // onSeekComplete publishes the confirmed position, not the requested one.
                player.seekTo(pos)
            }
        })
        s.isActive = true
        session = s
    }

    override fun onDestroy() {
        // The row must not outlive the audio (Muse, 22 Dec: «إزالة عند الوقوف»): every exit path removes it.
        unbindTimeline()
        runCatching { session?.isActive = false; session?.release() }
        session = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        // stopForeground only removes a row this instance is foreground with. A paused row was
        // reposted through NotificationManager, and a stop can also land on a fresh instance
        // that never went foreground — cancel by id so the row goes either way.
        runCatching {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(FGS_ID)
        }
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopEverything()
            ACTION_PAUSE -> pauseFromSystem()
            ACTION_RESUME -> resumeFromSystem()
            else -> {
                ensureChannel()
                val title = ListenPlayback.title.ifEmpty {
                    intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotEmpty() } ?: WorshipChrome.tr("رفيق")
                }
                bindTimeline()
                val notification = notification(title, playing = ListenPlayback.playing)
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(FGS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(FGS_ID, notification)
                }
                publish(if (ListenPlayback.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, title)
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

    /**
     * The system owns the progress UI and interpolates elapsed time from this position and update timestamp.
     * Duration is known only for recorded surahs; live radio carries no fake position, duration, or seek.
     */
    private fun publish(state: Int, title: String = ListenPlayback.title.ifEmpty { WorshipChrome.tr("رفيق") }) {
        val player = ListenPlayback.player
        val radio = ListenPlayback.isRadio
        val timeline = ListenTimeline.of(radio, player?.durationMs ?: 0L, player?.positionMs ?: 0L,
            player?.canSeek == true)
        val s = session ?: return
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,
                if (radio) WorshipChrome.tr("إذاعة القرآن الكريم") else WorshipChrome.tr("تلاوة"))
        timeline.durationMs?.let { metadata.putLong(MediaMetadata.METADATA_KEY_DURATION, it) }
        s.setMetadata(metadata.build())

        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (timeline.canSeek && state != PlaybackState.STATE_STOPPED) actions = actions or PlaybackState.ACTION_SEEK_TO
        val effectiveState = if (state == PlaybackState.STATE_PLAYING && player?.buffering == true)
            PlaybackState.STATE_BUFFERING else state
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(effectiveState, timeline.positionMs ?: PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    if (effectiveState == PlaybackState.STATE_PLAYING) 1f else 0f,
                    SystemClock.elapsedRealtime())
                .build()
        )
    }

    private fun repost(playing: Boolean) {
        val title = ListenPlayback.title.ifEmpty { WorshipChrome.tr("رفيق") }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(FGS_ID, notification(title, playing)) }
    }

    private fun pauseFromSystem() {
        ListenPlayback.player?.pause()
        publish(PlaybackState.STATE_PAUSED)
        repost(playing = false)
        RadioWidgetProvider.refreshAll(this)
    }

    private fun resumeFromSystem() {
        val resumed = ListenPlayback.player?.resume() == true
        if (resumed) {
            publish(PlaybackState.STATE_PLAYING)
            repost(playing = true)
        } else {
            // Nothing left to resume (the stream ended or the player was released): the row goes rather than
            // sitting there claiming audio the app cannot start again.
            stopEverything()
            return
        }
        RadioWidgetProvider.refreshAll(this)
    }

    private fun stopEverything() {
        ListenPlayback.player?.stop()
        ListenPlayback.clear()
        publish(PlaybackState.STATE_STOPPED)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(FGS_ID)
        }
        // The Quran widget shows the same player: a stop from the notification or the screen must reach it,
        // or the card keeps claiming audio that has ended.
        RadioWidgetProvider.refreshAll(this)
        stopSelf()
    }

    private fun action(icon: Int, label: String, intent: Intent, requestCode: Int): Notification.Action {
        val pi = PendingIntent.getService(this, requestCode, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(
            Icon.createWithResource(this, icon), label, pi,
        ).build()
    }

    /**
     * The surah cover the app actually has: there is no per-surah artwork in the tree, so the app's own mark
     * is the artwork rather than a blank square or an invented image.
     */
    private fun artwork(): Bitmap? = runCatching {
        BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
    }.getOrNull()

    private fun notification(title: String, playing: Boolean): Notification {
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 1, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val toggle = action(
            if (playing) R.drawable.rf_prayer_pause else R.drawable.rf_prayer_play,
            if (playing) WorshipChrome.tr("إيقاف مؤقت") else WorshipChrome.tr("تشغيل"),
            Intent(this, ListenPlaybackService::class.java).setAction(if (playing) ACTION_PAUSE else ACTION_RESUME),
            if (playing) 2 else 3,
        )
        val stop = action(
            R.drawable.rf_x, WorshipChrome.tr("إيقاف"),
            Intent(this, ListenPlaybackService::class.java).setAction(ACTION_STOP), 1,
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        builder
            .setSmallIcon(R.mipmap.ic_launcher)
            // A notification title is one line and the system cuts it: «إذاعة القرآن الكريم من القاهرة» reached
            // the status bar as «القرآن الكريم من» (Ahmed's screenshot, 24 Dec). The title now carries the short
            // name and the city moves to the second line, so the system drops «من القاهرة» first, not the name.
            .setContentTitle(if (ListenPlayback.isRadio) WorshipChrome.tr("إذاعة القرآن الكريم") else title)
            .setContentText(
                if (ListenPlayback.isRadio) WorshipChrome.tr("من القاهرة")
                else WorshipChrome.tr("تلاوة")
            )
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .addAction(toggle)
            .addAction(stop)
        artwork()?.let { builder.setLargeIcon(it) }
        session?.let { s ->
            // Metadata and the playback timeline are updated together by publish(), not by the notification art.
            builder.setStyle(
                Notification.MediaStyle()
                    .setMediaSession(s.sessionToken)
                    .setShowActionsInCompactView(0, 1)
            )
            open?.let { runCatching { s.setSessionActivity(it) } }
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL = "rafeeq_listen_playing_v1"
        private const val FGS_ID = 9917
        private const val ACTION_STOP = "eg.rafeeq.app.listen.STOP"
        private const val ACTION_PAUSE = "eg.rafeeq.app.listen.PAUSE"
        private const val ACTION_RESUME = "eg.rafeeq.app.listen.RESUME"
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, title: String) {
            // One player for all audio (Muse, 22 Dec): starting the player stops a running adhan and removes
            // its row, so two sounds never play over each other and no stale row is left behind.
            // The Mushaf/ayah/preview players register their stops the same way, so they go too.
            ListenPlayback.noteContext(context)
            ListenPlayback.stopExternal()
            runCatching {
                context.startService(
                    Intent(context, eg.rafeeq.app.notif.RafeeqAdhanService::class.java)
                        .setAction(eg.rafeeq.app.notif.RafeeqAdhanService.ACTION_STOP)
                )
            }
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
