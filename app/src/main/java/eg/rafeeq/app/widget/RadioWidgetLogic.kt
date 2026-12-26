package eg.rafeeq.app.widget

import eg.rafeeq.app.i18n.WorshipChrome

/**
 * What the widget has to say, decided without Android so it can be proved in a JVM test.
 *
 * The card is the Quran radio: its first tap starts the Cairo live stream, and while a surah
 * from «الاستماع» is playing it shows that instead and controls it. It never invents a state
 * the player is not in — the copy below only describes [RadioWidgetState], and the provider
 * fills that from the live player, never from what the last tap hoped for.
 *
 * A live stream has no position and no length, so the indicator is drawn for a recitation only
 * (main, 19 Dec 2026: a bar under a live stream is a bar that lies).
 */
data class RadioWidgetState(
    /** Audio is really running right now ([eg.rafeeq.app.worship.ui.ListenPlayback.playing]). */
    val live: Boolean = false,
    /** The live audio is the Cairo radio stream, not a surah. */
    val radio: Boolean = false,
    /** The title the player was started with (the surah name, or the radio's name). */
    val liveTitle: String = "",
    /** A start is in flight and nothing is playing yet. */
    val loading: Boolean = false,
    /** The last attempt failed, with the line the player reported. */
    val failed: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val paused: Boolean = false
)

/** What a tap on the round button does in this frame. */
enum class RadioWidgetAction { PLAY, STOP, CANCEL, RESUME }

/** The bar under the text: a recitation's position, and nothing else. */
enum class RadioWidgetIndicator { NONE, PROGRESS }

data class RadioWidgetFrame(
    val title: String,
    val name: String,
    val sub: String,
    val glyph: String,
    val action: RadioWidgetAction,
    val indicator: RadioWidgetIndicator,
    /** 0..[RadioWidgetLogic.BAR_MAX]; 0 whenever [indicator] is not PROGRESS. */
    val progress: Int,
    /**
     * Nothing is playing and nothing failed: the card is waiting for a tap. A field, not a comparison against the
     * idle sentence, so a wording change can never silently turn this state into another one.
     */
    val idle: Boolean = false,
)

object RadioWidgetLogic {
    const val BAR_MAX = 1000
    const val GLYPH_PLAY = "▶"
    const val GLYPH_STOP = "■"
    const val GLYPH_CANCEL = "✕"
    const val RADIO_NAME = "إذاعة القرآن الكريم من القاهرة"

    /** One user tap is one budget, including fallback servers; no repeated 20-second waits. */
    const val START_BUDGET_MS = 25_000L
    fun remainingStartBudget(startedElapsedMs: Long, nowElapsedMs: Long): Long =
        if (nowElapsedMs < startedElapsedMs) 0L
        else (START_BUDGET_MS - (nowElapsedMs - startedElapsedMs)).coerceAtLeast(0L)

    /** Pending start ages are checked alike by the display and by its button. */
    fun pendingAt(nowMillis: Long, startedAtMillis: Long, windowMillis: Long): Boolean =
        startedAtMillis > 0L && nowMillis >= startedAtMillis && nowMillis - startedAtMillis < windowMillis

    fun frame(state: RadioWidgetState): RadioWidgetFrame {
        val title = WorshipChrome.tr("إذاعة القرآن")
        val radioName = WorshipChrome.tr(RADIO_NAME)
        return when {
            state.live && state.radio -> RadioWidgetFrame(
                title = title,
                name = state.liveTitle.ifBlank { radioName },
                sub = WorshipChrome.tr("بث مباشر · اضغط توقف"),
                glyph = GLYPH_STOP,
                action = RadioWidgetAction.STOP,
                indicator = RadioWidgetIndicator.NONE,
                progress = 0
            )
            state.live -> RadioWidgetFrame(
                title = title,
                name = state.liveTitle.ifBlank { WorshipChrome.tr("تلاوة") },
                sub = WorshipChrome.tr("تلاوة · بيتشغّل دلوقتي"),
                glyph = GLYPH_STOP,
                action = RadioWidgetAction.STOP,
                indicator = if (state.durationMs > 0L) RadioWidgetIndicator.PROGRESS else RadioWidgetIndicator.NONE,
                progress = progressOf(state)
            )
            state.paused -> RadioWidgetFrame(
                title = title,
                name = state.liveTitle.ifBlank { if (state.radio) radioName else WorshipChrome.tr("تلاوة") },
                sub = WorshipChrome.tr("متوقف مؤقتًا · اضغط للاستكمال"),
                glyph = GLYPH_PLAY,
                action = RadioWidgetAction.RESUME,
                indicator = if (!state.radio && state.durationMs > 0L) RadioWidgetIndicator.PROGRESS else RadioWidgetIndicator.NONE,
                progress = if (state.radio) 0 else progressOf(state)
            )
            state.loading -> RadioWidgetFrame(
                title = title,
                name = state.liveTitle.ifBlank { radioName },
                sub = WorshipChrome.tr("جارٍ التشغيل… اضغط للإلغاء"),
                glyph = GLYPH_CANCEL,
                action = RadioWidgetAction.CANCEL,
                indicator = RadioWidgetIndicator.NONE,
                progress = 0
            )
            state.failed.isNotBlank() -> RadioWidgetFrame(
                title = title,
                name = radioName,
                sub = state.failed,
                glyph = GLYPH_PLAY,
                action = RadioWidgetAction.PLAY,
                indicator = RadioWidgetIndicator.NONE,
                progress = 0
            )
            else -> RadioWidgetFrame(
                title = title,
                name = radioName,
                sub = WorshipChrome.tr("اضغط تشغّل البث"),
                glyph = GLYPH_PLAY,
                action = RadioWidgetAction.PLAY,
                indicator = RadioWidgetIndicator.NONE,
                progress = 0,
                idle = true
            )
        }
    }

    /** The position as a fraction of the track, on the bar's own 0..BAR_MAX scale. */
    fun progressOf(state: RadioWidgetState): Int {
        if (state.durationMs <= 0L) return 0
        val fraction = state.positionMs.toDouble() / state.durationMs.toDouble()
        return (fraction * BAR_MAX).toInt().coerceIn(0, BAR_MAX)
    }
}
