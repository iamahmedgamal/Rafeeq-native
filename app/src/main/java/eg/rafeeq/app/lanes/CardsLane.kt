package eg.rafeeq.app.lanes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.cards.DailyCard
import eg.rafeeq.app.cards.DailyCardDeck
import eg.rafeeq.app.cards.DailyCardShareImage
import eg.rafeeq.app.cards.DailyCardTile
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.EmptyState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.worship.PrayerCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import eg.rafeeq.app.i18n.LanesChrome
import androidx.compose.ui.graphics.asImageBitmap
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.kit.RfCard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column

/**
 * Lane H: «بطاقة اليوم». Today's card from [DailyCardDeck] (same Cairo day the home
 * tile uses), full text, with next/previous browsing through the rotation pool, and
 * sharing as an image: story 1080×1920 or square 1080×1080 through the system share
 * sheet (the one FileProvider path, [AppServices.exportIo]), plus save-to-gallery.
 * The card names its real kind and source on the tile and on the image itself
 * ([eg.rafeeq.app.cards.DailyCardLabel]).
 */
object CardsLane : LaneEntry {
    override val tabId = "cards"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val today = remember(services) {
            services.clock().atZone(PrayerCalendar.EGYPT).toLocalDate().toString()
        }
        val pool = remember { DailyCardDeck.rotationPool() }
        val todayCard = remember(today) { eg.rafeeq.app.cards.PublishedDailyCards.cardForDay(context, today) }
        // Index into the pool once browsing starts; null = still on today's card.
        var browseIndex by remember { mutableStateOf<Int?>(null) }
        val shown = browseIndex?.let { pool.getOrNull(it) } ?: todayCard
        var busy by remember { mutableStateOf(false) }
        var note by remember { mutableStateOf<String?>(null) }
        // Set when the picture has been rendered and is waiting to be looked at; the gallery only sees it after that.
        var pendingSave by remember { mutableStateOf<DailyCard?>(null) }

        fun share(card: DailyCard, format: DailyCardShareImage.Format) {
            if (busy) return
            if (!services.exportIo.available()) {
                note = LanesChrome.tr("المشاركة مش متاحة دلوقتي.")
                return
            }
            busy = true
            note = null
            scope.launch {
                val ok = runCatching {
                    val bytes = withContext(Dispatchers.Default) {
                        DailyCardShareImage.render(card, format, context)
                    }
                    // A card whose complete text cannot be set legibly still shares: the words go instead.
                    if (bytes != null) services.exportIo.share(
                        DailyCardShareImage.fileName(card, format), "image/png", bytes,
                    ) else services.exportIo.share(
                        DailyCardShareImage.fileName(card, format).removeSuffix(".png") + ".txt",
                        "text/plain", DailyCardShareImage.textFor(card).toByteArray(),
                    )
                }.getOrDefault(false)
                busy = false
                if (!ok) note = LanesChrome.tr("المشاركة ما تمتش. جرّب تاني.")
            }
        }

        // Ahmed, 19 Dec: «الشكل يظهر قبل الحفظ». Saving used to render the story in the background and drop it in the
        // gallery, so the first time anyone saw the saved picture was in Photos. The picture is rendered first and
        // shown here; nothing reaches the gallery until it has been looked at.
        fun previewSave(card: DailyCard) {
            if (busy) return
            busy = true
            note = null
            scope.launch {
                val bytes = withContext(Dispatchers.Default) {
                    runCatching { DailyCardShareImage.render(card, DailyCardShareImage.Format.STORY, context) }.getOrNull()
                }
                busy = false
                if (bytes == null) note = LanesChrome.tr("مقدرتش أجهّز الصورة. جرّب تاني.") else pendingSave = card
            }
        }

        fun save(card: DailyCard) {
            if (busy) return
            busy = true
            note = null
            scope.launch {
                val ok = DailyCardShareImage.saveToGallery(
                    context, card, DailyCardShareImage.Format.STORY,
                )
                busy = false
                note = if (ok) {
                    LanesChrome.tr("اتحفظت صورة الستوري في معرض الصور.")
                } else {
                    LanesChrome.tr("الحفظ المباشر مش متاح على الجهاز ده. شارك الصورة واحفظها من هناك.")
                }
            }
        }

        ScreenScaffold(LanesChrome.tr("بطاقة اليوم"), nav) {
            if (shown == null) {
                EmptyState(LanesChrome.tr("مفيش بطاقة النهاردة"), LanesChrome.tr("جرّب تفتح الشاشة تاني بعد شوية."))
            } else {
                DailyCardTile(shown, onShare = { share(shown, DailyCardShareImage.Format.STORY) })
                // One row, one line each: the default 24dp button side
                // padding left ~67dp of text width per third and every
                // label wrapped to two lines. Tight side padding gives the
                // label the width instead.
                val tightPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RfButton(
                        LanesChrome.tr("مشاركة ستوري"),
                        onClick = { share(shown, DailyCardShareImage.Format.STORY) },
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        contentPadding = tightPadding,
                    )
                    RfButtonSecondary(
                        LanesChrome.tr("مشاركة مربعة"),
                        onClick = { share(shown, DailyCardShareImage.Format.SQUARE) },
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        contentPadding = tightPadding,
                    )
                    RfButtonSecondary(
                        LanesChrome.tr("حفظ الصورة"),
                        onClick = { previewSave(shown) },
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        contentPadding = tightPadding,
                    )
                }
                note?.let { MutedText(it) }
                pendingSave?.let { card ->
                    androidx.compose.ui.window.Dialog(onDismissRequest = { pendingSave = null }) {
                        RfCard {
                            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                                Text(LanesChrome.tr("دي الصورة اللي هتتحفظ"), fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
                                val bitmap = remember(card.id) {
                                    runCatching {
                                        val bytes = DailyCardShareImage.render(card, DailyCardShareImage.Format.STORY, context)
                                            ?: return@runCatching null
                                        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()
                                    }.getOrNull()
                                }
                                if (bitmap != null) androidx.compose.foundation.Image(
                                    bitmap = bitmap, contentDescription = null,
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RfButton(LanesChrome.tr("احفظ في المعرض"), onClick = { pendingSave = null; save(card) }, modifier = Modifier.weight(1f), enabled = !busy)
                                    RfButtonSecondary(LanesChrome.tr("إلغاء"), onClick = { pendingSave = null }, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                // The floating «R» pill stands on the physical right, and this row's first child starts at the
                // physical right - so at rest the pill covered the corner of «البطاقة اللي قبلها» (main, 28 Dec).
                // Content inside a scroll does not make a control safe by itself: this lane can fit the screen, so
                // the row cannot always be scrolled clear of the pill. It keeps the one reserve every fixed control
                // keeps - absolutePadding on the physical right, because «end» is the physical LEFT in Arabic.
                Row(
                    Modifier.fillMaxWidth().absolutePadding(right = eg.rafeeq.app.ui.EdgeClearance.FAB_END_RESERVE_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RfButtonSecondary(
                        LanesChrome.tr("البطاقة اللي قبلها"),
                        onClick = {
                            val cur = browseIndex ?: pool.indexOfFirst { it.id == todayCard?.id }.coerceAtLeast(0)
                            browseIndex = if (pool.isEmpty()) null else (cur - 1 + pool.size) % pool.size
                            note = null
                        },
                        modifier = Modifier.weight(1f),
                        enabled = pool.isNotEmpty()
                    )
                    RfButtonSecondary(
                        LanesChrome.tr("بطاقة تانية"),
                        onClick = {
                            val cur = browseIndex ?: pool.indexOfFirst { it.id == todayCard?.id }.coerceAtLeast(0)
                            browseIndex = if (pool.isEmpty()) null else (cur + 1) % pool.size
                            note = null
                        },
                        modifier = Modifier.weight(1f),
                        enabled = pool.isNotEmpty()
                    )
                }
                if (browseIndex != null) {
                    // The same reserve as the row above, for the same reason: while browsing this button is the
                    // last control in the lane and the pill stands on its physical-right end (main, 28 Dec).
                    RfButtonSecondary(
                        LanesChrome.tr("ارجع لبطاقة النهاردة"),
                        onClick = { browseIndex = null; note = null },
                        modifier = Modifier.fillMaxWidth()
                            .absolutePadding(right = eg.rafeeq.app.ui.EdgeClearance.FAB_END_RESERVE_DP.dp)
                    )
                }
            }
        }
    }
}
