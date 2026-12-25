package eg.rafeeq.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.worship.WorshipData
import eg.rafeeq.app.worship.ui.ListenPlayback
import eg.rafeeq.app.worship.ui.ListenPlaybackService

/**
 * The Quran-listening home-screen widget: one tap plays or stops, the surah name says what is
 * playing, and the bar under it is the position (a sweep while a live stream runs).
 *
 * It drives the same player the worship screen drives ([ListenPlayback]) and the same background
 * service, so the card can never claim a state the audio is not in, and the app never has to open
 * for playback to start. The surah it plays is the one selected in «الاستماع» (the same
 * `rafeeq_listen_surah` / `rafeeq_listen_reciter` keys the screen writes), read through the same
 * store, so the widget and the screen can never disagree about what plays next.
 *
 * Layout, colours and the gold indicator bar are the ones the prayer and expenses widgets already
 * use; nothing here introduces a new shape.
 */
class RadioWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) render(context, manager, id)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        render(context, manager, appWidgetId)
    }

    /** The last card is gone: nothing left to redraw, so the position tick stops with it. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        if (remainingWidgets(context) == 0) scheduleTick(context, false)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        scheduleTick(context, false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE -> {
                applySavedLang(context)
                toggle(context)
            }
            ACTION_TICK -> {
                applySavedLang(context)
                refreshAll(context)
            }
        }
    }

    companion object {
        const val PREFS = "rafeeq_widget_radio"
        private const val KEY_PENDING_AT = "pendingAt"
        private const val KEY_FAILED = "failed"
        /** The stream that last worked, so the next tap starts there instead of at server one. */
        private const val KEY_SERVER = "server"

        private const val ACTION_TOGGLE = "eg.rafeeq.app.widget.RADIO_TOGGLE"
        private const val ACTION_TICK = "eg.rafeeq.app.widget.RADIO_TICK"
        private const val REQUEST_TOGGLE = 9914
        private const val REQUEST_OPEN = 9915
        private const val REQUEST_TICK = 9916

        /** A start that has not produced audio in this long is not "loading" any more. */
        private const val PENDING_WINDOW_MS = 25_000L

        /** How often the position bar is redrawn while a surah plays; a live sweep needs no wake-ups. */
        private const val TICK_MS = 15_000L

        /** Sealed like every other preferences file: the failure line can carry a server name or a URL. */
        private fun prefs(context: Context) =
            eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS)

        private fun remainingWidgets(context: Context): Int {
            val manager = AppWidgetManager.getInstance(context) ?: return 0
            val ids = manager.getAppWidgetIds(ComponentName(context, RadioWidgetProvider::class.java))
            return ids?.size ?: 0
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, RadioWidgetProvider::class.java))
            if (ids == null) return
            for (id in ids) render(context, manager, id)
        }

        private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            applySavedLang(context)
            val prefs = prefs(context)
            val player = ListenPlayback.player
            val live = ListenPlayback.playing
            val radio = live && ListenPlayback.isRadio
            val pendingAt = prefs.getLong(KEY_PENDING_AT, 0L)
            // A non-negative window (build review, 25 Dec): elapsedRealtime() restarts at boot while the stored
            // timestamp does not, so after a reboot the difference was negative, always "less than the window",
            // and the widget sat on «بيحمّل» forever. A stamp from the previous boot is stale, not pending.
            val sincePending = SystemClock.elapsedRealtime() - pendingAt
            val loading = !live && pendingAt > 0L && sincePending >= 0L && sincePending < PENDING_WINDOW_MS
            val state = RadioWidgetState(
                live = live,
                radio = radio,
                liveTitle = ListenPlayback.title,
                loading = loading,
                failed = prefs.getString(KEY_FAILED, "").orEmpty(),
                positionMs = if (live && !radio) player?.positionMs ?: 0L else 0L,
                durationMs = if (live && !radio) player?.durationMs ?: 0L else 0L
            )
            val frame = RadioWidgetLogic.frame(state)
            val views = if (Build.VERSION.SDK_INT >= 31) {
                RemoteViews(mapOf(
                    SizeF(180f, 60f) to buildViews(context, frame, compact = true),
                    SizeF(250f, 110f) to buildViews(context, frame, compact = false),
                ))
            } else buildViews(context, frame, compactWidgetForLegacy(context, manager, widgetId))
            manager.updateAppWidget(widgetId, views)
            scheduleTick(context, live && !radio)
        }

        private fun buildViews(context: Context, frame: RadioWidgetFrame, compact: Boolean): RemoteViews {
            val short = compact || context.resources.configuration.fontScale >= 1.5f
            val layout = if (short) R.layout.rafeeq_widget_radio else R.layout.rafeeq_widget_radio_tall
            val views = RemoteViews(context.packageName, layout)
            views.setInt(R.id.widget_radio_root, "setLayoutDirection", widgetLayoutDirection())
            val cairoRadio = frame.name == WorshipChrome.tr(RadioWidgetLogic.RADIO_NAME)
            val main = if (cairoRadio) frame.title else frame.name
            val sub = if (cairoRadio && !short) listOf(WorshipChrome.tr("من القاهرة"), frame.sub)
                .filter { it.isNotBlank() }.joinToString(" · ") else frame.sub
            views.setViewVisibility(R.id.widget_radio_title, if (short || cairoRadio) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_radio_title, frame.title)
            views.setTextViewText(R.id.widget_radio_main, main)
            views.setTextViewText(R.id.widget_radio_sub, sub)
            views.setViewVisibility(R.id.widget_radio_sub, if (sub.isEmpty()) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_radio_btn, frame.glyph)
            views.setContentDescription(R.id.widget_radio_btn, actionLabel(frame.action))
            views.setContentDescription(
                R.id.widget_radio_root,
                listOf(frame.title, frame.name, frame.sub).filter { it.isNotBlank() }.joinToString("، ")
            )

            when (frame.indicator) {
                RadioWidgetIndicator.NONE -> views.setViewVisibility(R.id.widget_radio_progress, View.GONE)
                RadioWidgetIndicator.PROGRESS -> {
                    views.setViewVisibility(R.id.widget_radio_progress, View.VISIBLE)
                    views.setProgressBar(R.id.widget_radio_progress, RadioWidgetLogic.BAR_MAX, frame.progress, false)
                }
            }

            val toggle = PendingIntent.getBroadcast(
                context, REQUEST_TOGGLE,
                Intent(context, RadioWidgetProvider::class.java).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_radio_btn, toggle)

            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.putExtra("rafeeq_route", "worship")
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (launch != null) {
                views.setOnClickPendingIntent(
                    R.id.widget_radio_root,
                    PendingIntent.getActivity(
                        context, REQUEST_OPEN, launch,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }

            return views
        }

        private fun actionLabel(action: RadioWidgetAction): String = when (action) {
            RadioWidgetAction.STOP -> WorshipChrome.tr("إيقاف")
            RadioWidgetAction.CANCEL -> WorshipChrome.tr("إلغاء")
            RadioWidgetAction.PLAY -> WorshipChrome.tr("تشغيل")
        }

        private fun toggle(context: Context) {
            val prefs = prefs(context)
            if (ListenPlayback.playing) {
                stop(context)
                return
            }
            val pendingAt = prefs.getLong(KEY_PENDING_AT, 0L)
            val connecting = pendingAt > 0L && SystemClock.elapsedRealtime() - pendingAt < PENDING_WINDOW_MS
            if (connecting) {
                // The tap that cancels a start still in flight, exactly as the screen's own button does.
                prefs.putLong(KEY_PENDING_AT, 0L)
                ListenPlayback.player?.stop()
                ListenPlayback.clear()
                ListenPlaybackService.stop(context)
                refreshAll(context)
                return
            }
            play(context)
        }

        /**
         * Starts the Cairo live stream through the player and service the app itself uses, and
         * walks the same server list the screen walks: one dead edge host must not make the card
         * look broken. Every outcome lands back in the widget — prepared → playing, the last
         * server's error → that line, a dropped stream → the idle card again.
         */
        private fun play(context: Context) {
            val server = prefs(context).getInt(KEY_SERVER, 0).coerceIn(0, WorshipData.RADIO_FALLBACKS.size - 1)
            playRadio(context, server, WorshipData.RADIO_FALLBACKS.size)
        }

        private fun playRadio(context: Context, server: Int, attemptsLeft: Int) {
            val prefs = prefs(context)
            val name = WorshipChrome.tr(RadioWidgetLogic.RADIO_NAME)
            prefs.putLong(KEY_PENDING_AT, SystemClock.elapsedRealtime())
            prefs.putString(KEY_FAILED, "")
            prefs.putInt(KEY_SERVER, server)
            val player = ListenPlayback.obtain(context)
            player.play(
                WorshipData.RADIO_FALLBACKS[server], name,
                onError = { message ->
                    if (message.isNotEmpty() && attemptsLeft > 1) {
                        playRadio(context, (server + 1) % WorshipData.RADIO_FALLBACKS.size, attemptsLeft - 1)
                    } else {
                        prefs.putLong(KEY_PENDING_AT, 0L)
                        prefs.putString(KEY_FAILED, message)
                        // The last server failed: no sound, so no row claiming one either.
                        ListenPlayback.clear()
                        ListenPlaybackService.stop(context)
                        refreshAll(context)
                    }
                },
                onPrepared = {
                    prefs.putLong(KEY_PENDING_AT, 0L)
                    prefs.putString(KEY_FAILED, "")
                    ListenPlayback.mark(name, radio = true)
                    ListenPlaybackService.start(context, name)
                    refreshAll(context)
                }
            )
            refreshAll(context)
        }

        private fun stop(context: Context) {
            prefs(context).putLong(KEY_PENDING_AT, 0L)
            prefs(context).putString(KEY_FAILED, "")
            ListenPlayback.player?.stop()
            ListenPlayback.clear()
            ListenPlaybackService.stop(context)
            refreshAll(context)
        }

        /**
         * The position bar is redrawn while a surah plays. Inexact on purpose: this is a redraw,
         * not a deadline, so it needs no exact-alarm permission and doze may delay it harmlessly.
         */
        private fun scheduleTick(context: Context, active: Boolean) {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, RadioWidgetProvider::class.java).setAction(ACTION_TICK)
            val pending = PendingIntent.getBroadcast(
                context, REQUEST_TICK, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (!active) {
                alarms.cancel(pending)
                return
            }
            try {
                alarms.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + TICK_MS, pending)
            } catch (_: Exception) {
                // A launcher-only redraw is never worth crashing over.
            }
        }
    }
}
