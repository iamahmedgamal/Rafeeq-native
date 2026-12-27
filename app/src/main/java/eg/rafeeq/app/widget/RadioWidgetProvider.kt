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
            // An app update must repaint the cards already on the home screen: the launcher keeps
            // the last RemoteViews it was given, so without this an updated app kept drawing the
            // old layout until the widget was removed and added again.
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                applySavedLang(context)
                refreshAll(context)
            }
        }
    }

    companion object {
        const val PREFS = "rafeeq_widget_radio"
        private const val KEY_PENDING_AT = "pendingWallAt"
        private const val KEY_FAILED = "failed"
        /** The stream that last worked, so the next tap starts there instead of at server one. */
        private const val KEY_SERVER = "server"

        private const val ACTION_TOGGLE = "eg.rafeeq.app.widget.RADIO_TOGGLE"
        private const val ACTION_TICK = "eg.rafeeq.app.widget.RADIO_TICK"
        private const val REQUEST_TOGGLE = 9914
        private const val REQUEST_OPEN = 9915
        private const val REQUEST_TICK = 9916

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

        private fun widgetState(context: Context): RadioWidgetState {
            val prefs = prefs(context)
            val player = ListenPlayback.player
            val live = ListenPlayback.playing
            val paused = player?.paused == true && ListenPlayback.title.isNotBlank()
            val loading = !live && !paused && player?.preparing == true
            val radio = if (live || paused) ListenPlayback.isRadio else loading && player?.requestedRadio == true
            // A wall-clock marker alone does not mean a player exists (process may have died).
            if (!loading && prefs.getLong(KEY_PENDING_AT, 0L) != 0L) prefs.putLong(KEY_PENDING_AT, 0L)
            return RadioWidgetState(
                live = live, radio = radio, paused = paused,
                liveTitle = if (loading) player?.requestedTitle.orEmpty() else ListenPlayback.title,
                loading = loading, failed = prefs.getString(KEY_FAILED, "").orEmpty(),
                positionMs = if ((live || paused) && !radio) player?.positionMs ?: 0L else 0L,
                durationMs = if ((live || paused) && !radio) player?.durationMs ?: 0L else 0L,
            )
        }

        private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            applySavedLang(context)
            val state = widgetState(context)
            val frame = RadioWidgetLogic.frame(state)
            val placed = widgetPlacedBounds(context, manager.getAppWidgetOptions(widgetId))
            val fallback = listOf(WidgetBounds(146, 40), WidgetBounds(146, 60), WidgetBounds(146, 110),
                WidgetBounds(250, 110), WidgetBounds(250, 160))
            val views = responsiveWidgetViews(placed, fallback, WidgetBounds(146, 60)) { bounds ->
                buildViews(context, frame, state.live && state.radio, bounds)
            }
            manager.updateAppWidget(widgetId, views)
            // There is no periodic launcher refresh; repaint a pending start until it resolves or expires.
            scheduleTick(context, state.loading || (state.live && !state.radio))
        }

        /** The reciter the Listen screen has selected, or "" when it cannot be read. */
        private fun listenReciterName(context: Context): String = runCatching {
            val kv = eg.rafeeq.app.lanes.KvWorship(
                eg.rafeeq.app.sync.SyncingKeyValueStore(
                    eg.rafeeq.app.storage.PrefsStore(context.applicationContext)
                )
            )
            val id = kv.get("rafeeq_listen_reciter")
            eg.rafeeq.app.worship.WorshipData.RECITERS.firstOrNull { it.id == id }?.name.orEmpty()
        }.getOrDefault("")

        internal fun buildViews(context: Context, frame: RadioWidgetFrame, liveBroadcast: Boolean, bounds: WidgetBounds): RemoteViews {
            val fontScale = context.resources.configuration.fontScale
            val short = bounds.short || (bounds.heightDp < 160 && fontScale >= 1.5f)
            val shallow = bounds.heightDp < 52
            val layout = when {
                shallow -> R.layout.rafeeq_widget_radio_shallow
                bounds.short || (!bounds.narrow && bounds.heightDp < 220) -> R.layout.rafeeq_widget_radio
                !bounds.narrow -> R.layout.rafeeq_widget_radio_wide_tall
                else -> R.layout.rafeeq_widget_radio_tall
            }
            val views = RemoteViews(context.packageName, layout)
            val palette = WidgetPalette.of(context)
            views.setInt(R.id.widget_radio_root, "setBackgroundResource", palette.card("radio", bounds.short))
            views.setInt(R.id.widget_radio_btn, "setBackgroundResource", palette.action)
            views.setInt(R.id.widget_radio_live, "setBackgroundResource", palette.livePill)
            views.setImageViewResource(R.id.widget_radio_live_dot, palette.liveDot)
            palette.ink(views, R.color.widget_text_primary, R.id.widget_radio_main)
            palette.ink(views, R.color.widget_text_secondary, R.id.widget_radio_title, R.id.widget_radio_sub)
            palette.ink(views, R.color.widget_accent, R.id.widget_radio_live_label)
            palette.ink(views, R.color.widget_action_ink, R.id.widget_radio_btn)
            palette.radioProgress(views, R.id.widget_radio_progress)
            views.setInt(R.id.widget_radio_root, "setLayoutDirection", widgetLayoutDirection())
            val cairoRadio = frame.name == WorshipChrome.tr(RadioWidgetLogic.RADIO_NAME)
            val english = eg.rafeeq.app.i18n.Strings.lang == "en"
            val main = if (!cairoRadio) frame.name else if (english) "Holy Quran" else "القرآن الكريم"
            val sub = if (cairoRadio && !short) listOf(WorshipChrome.tr("من القاهرة"), frame.sub)
                .filter { it.isNotBlank() }.joinToString(" · ") else frame.sub
            views.setViewVisibility(R.id.widget_radio_title, if (short || cairoRadio || fontScale >= 1.5f) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_radio_title, frame.title)
            views.setTextViewText(R.id.widget_radio_main, main)
            // A playing surah names its reciter under the surah (the approved design's second line).
            // Read from the same store the Listen screen writes, so the card can never invent a name.
            // The card names the reciter that will actually play: under the surah name while it plays, and on the
            // waiting card too (the preview promises it, and the name is real data from the Listen screen's store).
            // With nothing chosen it asks for a reciter instead of inventing one.
            // A reciter belongs to a recitation, not to the idle card (review, 27 Dec): a name chosen inside the
            // app was showing under a radio that was not playing. The waiting card says what the stream is.
            val reciterName = when {
                frame.action == RadioWidgetAction.STOP && frame.indicator == RadioWidgetIndicator.PROGRESS -> listenReciterName(context)
                else -> ""
            }
            val subText = when {
                // Board: one quiet line under the title while the broadcast runs.
                liveBroadcast && cairoRadio -> WorshipChrome.tr("من القاهرة")
                reciterName.isNotBlank() -> reciterName
                // The radio is one live stream; there is no reciter to choose on the widget (Ahmed, 27 Dec). The
                // reciter picker stays on the Quran screen inside the app.
                frame.idle -> WorshipChrome.tr("بث مباشر")
                else -> sub
            }
            views.setTextViewText(R.id.widget_radio_sub, subText)
            views.setViewVisibility(R.id.widget_radio_sub, if (subText.isEmpty() || shallow) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_radio_btn, if (liveBroadcast) "" else frame.glyph)
            if (liveBroadcast) views.setInt(R.id.widget_radio_btn, "setBackgroundResource",
                if (palette.dark) R.drawable.rafeeq_widget_pause_dark else R.drawable.rafeeq_widget_pause_light)
            views.setContentDescription(R.id.widget_radio_btn, actionLabel(frame.action))
            views.setContentDescription(
                R.id.widget_radio_root,
                listOf(frame.title, frame.name, subText, frame.sub).filter { it.isNotBlank() }.distinct().joinToString("، ")
            )

            // «مباشر» says what the stream is doing right now, so it shows exactly while the bar does.
            views.setViewVisibility(
                R.id.widget_radio_live,
                if (liveBroadcast && !short) View.VISIBLE else View.GONE,
            )
            views.setTextViewText(R.id.widget_radio_live_label, if (eg.rafeeq.app.i18n.Strings.lang == "en") "LIVE" else "مباشر")
            when (frame.indicator) {
                // Ahmed (27 Dec): with nothing playing the whole bottom row was empty and the card
                // read as half-drawn. The track stays, at zero, so the row is a progress line waiting
                // rather than a hole.
                RadioWidgetIndicator.NONE -> {
                    views.setViewVisibility(R.id.widget_radio_progress, if (shallow) View.GONE else View.VISIBLE)
                    views.setProgressBar(R.id.widget_radio_progress, RadioWidgetLogic.BAR_MAX, 0, false)
                }
                RadioWidgetIndicator.PROGRESS -> {
                    views.setViewVisibility(R.id.widget_radio_progress, if (shallow) View.GONE else View.VISIBLE)
                    views.setProgressBar(R.id.widget_radio_progress, RadioWidgetLogic.BAR_MAX, frame.progress, false)
                }
            }

            // Board: a sound line beside the button while live. It is a fixed "on air" mark, not a
            // position (a live stream has none); the frame's indicator stays NONE.
            if (liveBroadcast && !shallow) {
                views.setViewVisibility(R.id.widget_radio_progress, View.VISIBLE)
                views.setProgressBar(R.id.widget_radio_progress, RadioWidgetLogic.BAR_MAX, 220, false)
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
            RadioWidgetAction.RESUME -> WorshipChrome.tr("استكمال")
        }

        private fun toggle(context: Context) {
            when (RadioWidgetLogic.frame(widgetState(context)).action) {
                RadioWidgetAction.STOP, RadioWidgetAction.CANCEL -> stop(context)
                RadioWidgetAction.PLAY -> play(context)
                RadioWidgetAction.RESUME -> {
                    val player = ListenPlayback.player
                    val title = ListenPlayback.title
                    if (player?.paused == true && title.isNotBlank() && player.resume()) {
                        prefs(context).putString(KEY_FAILED, "")
                        ListenPlaybackService.start(context, title)
                        refreshAll(context)
                    } else {
                        // Never replace an interrupted recitation with radio without a new tap.
                        stop(context)
                    }
                }
            }
        }

        /**
         * Starts the Cairo live stream through the player and service the app itself uses, and
         * walks the same server list the screen walks: one dead edge host must not make the card
         * look broken. Every outcome lands back in the widget — prepared → playing, the last
         * server's error → that line, a dropped stream → the idle card again.
         */
        private fun play(context: Context) {
            val server = prefs(context).getInt(KEY_SERVER, 0).coerceIn(0, WorshipData.RADIO_FALLBACKS.size - 1)
            playRadio(context, server, WorshipData.RADIO_FALLBACKS.size, SystemClock.elapsedRealtime())
        }

        private fun playRadio(context: Context, server: Int, attemptsLeft: Int, startedElapsedMs: Long) {
            val prefs = prefs(context)
            val name = WorshipChrome.tr(RadioWidgetLogic.RADIO_NAME)
            prefs.putLong(KEY_PENDING_AT, System.currentTimeMillis())
            prefs.putString(KEY_FAILED, "")
            prefs.putInt(KEY_SERVER, server)
            val player = ListenPlayback.obtain(context)
            val remaining = RadioWidgetLogic.remainingStartBudget(startedElapsedMs, SystemClock.elapsedRealtime())
            player.playWithin(
                WorshipData.RADIO_FALLBACKS[server], name, remaining,
                onError = { message ->
                    val left = RadioWidgetLogic.remainingStartBudget(startedElapsedMs, SystemClock.elapsedRealtime())
                    if (message.isNotEmpty() && attemptsLeft > 1 && left > 0L) {
                        playRadio(context, (server + 1) % WorshipData.RADIO_FALLBACKS.size, attemptsLeft - 1, startedElapsedMs)
                    } else {
                        prefs.putLong(KEY_PENDING_AT, 0L)
                        prefs.putString(KEY_FAILED, if (message.isNotEmpty() && left == 0L) WorshipChrome.tr("تعذر تشغيل البث حالياً — تأكد من الاتصال بالإنترنت وجرّب بعد شوية.") else message)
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
