package eg.rafeeq.app.widget

import eg.rafeeq.app.i18n.WorshipChrome

/**
 * What the widget has to say, decided without Android so it can be proved in a JVM test.
 *
 * The widget shows the same single player the worship screen uses ([eg.rafeeq.app.worship.ui.ListenPlayback]):
 * the surah the person picked in «الاستماع», or the Cairo radio when that is what is running. It never
 * invents a state the player is not in — the copy below only describes [RadioWidgetState], and the
 * provider fills that from the live player, never from what the last tap hoped for.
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
    /** The surah the worship screen has selected — what the play button starts. */
    val surahName: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

/** What a tap on the round button does in this frame. */
enum class RadioWidgetAction { PLAY, STOP, CANCEL }

/** How the indicator under the text behaves. */
enum class RadioWidgetIndicator {
    /** Nothing playing: the bar is not drawn. */
    NONE,
    /** A live stream, or a start still connecting: the bar sweeps, because there is no length to fill. */
    LIVE,
    /** A surah with a known length: the bar fills with the position. */
    PROGRESS
}

data class RadioWidgetFrame(
    val title: String,
    val name: String,
    val sub: String,
    val glyph: String,
    val action: RadioWidgetAction,
    val indicator: RadioWidgetIndicator,
    /** 0..[RadioWidgetLogic.BAR_MAX]; 0 whenever [indicator] is not PROGRESS. */
    val progress: Int
)

object RadioWidgetLogic {
    const val BAR_MAX = 1000
    const val GLYPH_PLAY = "▶"
    const val GLYPH_STOP = "■"
    const val GLYPH_CANCEL = "✕"
    const val RADIO_NAME = "إذاعة القرآن الكريم من القاهرة"

    fun frame(state: RadioWidgetState): RadioWidgetFrame {
        val title = WorshipChrome.tr("إذاعة القرآن")
        val surah = state.surahName.ifBlank { WorshipChrome.tr("افتح رفيق واختار سورة") }
        return when {
            state.live && state.radio -> RadioWidgetFrame(
                title = title,
                name = state.liveTitle.ifBlank { WorshipChrome.tr(RADIO_NAME) },
                sub = WorshipChrome.tr("بث مباشر · اضغط توقف"),
                glyph = GLYPH_STOP,
                action = RadioWidgetAction.STOP,
                indicator = RadioWidgetIndicator.LIVE,
                progress = 0
            )
            state.live -> RadioWidgetFrame(
                title = title,
                name = state.liveTitle.ifBlank { surah },
                sub = WorshipChrome.tr("تلاوة · بيتشغّل دلوقتي"),
                glyph = GLYPH_STOP,
                action = RadioWidgetAction.STOP,
                indicator = if (state.durationMs > 0L) RadioWidgetIndicator.PROGRESS else RadioWidgetIndicator.LIVE,
                progress = progressOf(state)
            )
            state.loading -> RadioWidgetFrame(
                title = title,
                name = surah,
                sub = WorshipChrome.tr("جاري التشغيل… اضغط للإلغاء"),
                glyph = GLYPH_CANCEL,
                action = RadioWidgetAction.CANCEL,
                indicator = RadioWidgetIndicator.LIVE,
                progress = 0
            )
            state.failed.isNotBlank() -> RadioWidgetFrame(
                title = title,
                name = surah,
                sub = state.failed,
                glyph = GLYPH_PLAY,
                action = RadioWidgetAction.PLAY,
                indicator = RadioWidgetIndicator.NONE,
                progress = 0
            )
            else -> RadioWidgetFrame(
                title = title,
                name = surah,
                sub = WorshipChrome.tr("اضغط تشغّل التلاوة"),
                glyph = GLYPH_PLAY,
                action = RadioWidgetAction.PLAY,
                indicator = RadioWidgetIndicator.NONE,
                progress = 0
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
