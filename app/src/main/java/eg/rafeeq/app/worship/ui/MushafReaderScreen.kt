package eg.rafeeq.app.worship.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.worship.AudioEngine
import eg.rafeeq.app.worship.TafsirItem
import eg.rafeeq.app.worship.AyahQueue
import eg.rafeeq.app.worship.NoAudioEngine
import eg.rafeeq.app.worship.QueuedAyah
import eg.rafeeq.app.worship.MushafIndex
import eg.rafeeq.app.worship.MushafPage
import eg.rafeeq.app.worship.WirdResumeReader
import eg.rafeeq.app.worship.WorshipData
import kotlinx.coroutines.withTimeoutOrNull
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * The page raster the reader draws. The live implementation decodes the downloaded page files;
 * until it exists nothing is on disk and the reader shows the not-downloaded state.
 */
interface MushafPageSource {
    fun page(page: Int): ImageBitmap?
}

object EmptyMushafPages : MushafPageSource {
    override fun page(page: Int): ImageBitmap? = null
}

/** The page's ayahs. The live implementation reads the cache and then the API; a null means no text for this page. */
interface MushafPageText {
    fun page(page: Int): MushafPage?
}

object NoMushafPageText : MushafPageText {
    override fun page(page: Int): MushafPage? = null
}

/** The tafsir entries for a page in an edition; empty means none loaded yet. */
interface MushafTafsir {
    fun items(page: Int, edition: String): List<TafsirItem>
}

object NoMushafTafsir : MushafTafsir {
    override fun items(page: Int, edition: String): List<TafsirItem> = emptyList()
}

/** The three reading modes, in the order the mode button cycles them (Worship.jsx:826). */
enum class ReaderMode(val key: String, private val labelKey: String) {
    DAY("day", "نهاري"), SEPIA("sepia", "ورقي"), NIGHT("night", "ليلي");

    val label: String get() = WorshipChrome.tr(labelKey)

    fun next(): ReaderMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(key: String?): ReaderMode = entries.firstOrNull { it.key == key } ?: DAY
    }
}

// NOTE (2026-12-15): the @Composable MushafReaderScreen that used to live here was deleted. It was a
// second reader screen with the same name as the live one (eg.rafeeq.app.mushaf.MushafReaderScreen,
// mounted by MushafWiring), it had no caller left, and editing a colour here while the user saw the
// other screen is exactly how the tafsir-contrast fix went to the wrong file. What stays are the
// seams MushafOffline and the screenshot tests still reference.
