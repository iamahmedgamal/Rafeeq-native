package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.mushaf.isUnmeteredConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.worship.*
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** Page files and the offline store. The seam the download block talks to; in production the caller
 * passes [eg.rafeeq.app.mushaf.MushafModule.downloadCache], the adapter over the Mushaf module's real
 * disk cache (archive PNG / verified SVG, validated per page). There is deliberately NO empty default:
 * a screen that can download must be handed a cache, so the path a user reaches always reads the real
 * cache after the first download. [NoMushafCache] exists only as an explicit test double for the
 * nothing-cached state. */
interface MushafCache {
    fun cachedPages(): Int
    fun isCached(page: Int): Boolean
    suspend fun download(page: Int): Boolean
    fun clear()
}

object NoMushafCache : MushafCache {
    override fun cachedPages() = 0
    override fun isCached(page: Int) = false
    override suspend fun download(page: Int) = false
    override fun clear() {}
}

/** 2. المصحف: resume card, tools, download block, bookmarks, quick jump (Worship.jsx:1121-1215). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MushafScreen(
    services: AppServices,
    onOpenPage: ((Int) -> Unit)? = null,
    cache: MushafCache,
    /** Render-test seams: the settings open, a surah typed in the search, a download part-way (done, total, failed). */
    startSettingsOpen: Boolean = false,
    startQuery: String = "",
    startDownload: Triple<Int, Int, Int>? = null,
    /** Bumped by the host when the reader closes, so a mark made inside it shows here. */
    bookmarksVersion: Int = 0,
    /** التلاوة المسموعة من mp3quran v4 (قائمة القراء + صوت السورة). null في الرندر بدون شبكة. */
    audio: eg.rafeeq.app.mushaf.MushafAudioAccess? = null
) {
    val kv = remember { KvWorship(services.store) }
    val p = LocalRafeeq.current
    val now = services.clock()
    // Read fresh on every composition, not remembered: returning from the
    // reader (which saves the last-read page/ayah locally, offline too)
    // must show the new position, not the one from first composition.
    val resume = WirdResumeReader.readWirdResume(kv, services.clock())
    val bookmarks = remember(bookmarksVersion) { WirdResumeReader.readBookmarks(kv) }
    var settingsOpen by remember { mutableStateOf(startSettingsOpen) }
    // Default = the voice playback actually uses (MushafReciters.default),
    // and a saved legacy id resolves to its canonical id — the name shown
    // here must be the voice the reader plays (2026-12-15).
    var reciter by remember {
        mutableStateOf(
            kv.get("rafeeq_reciter")
                ?.let { eg.rafeeq.app.mushaf.MushafReciters.byId(it)?.id }
                ?: eg.rafeeq.app.mushaf.MushafReciters.default().id
        )
    }
    var jump by rememberSaveable { mutableStateOf("") }
    var query by remember { mutableStateOf(startQuery) }
    var juz by rememberSaveable { mutableStateOf(1) }
    var busy by remember { mutableStateOf(startDownload != null) }
    var done by remember { mutableStateOf(startDownload?.first ?: 0) }
    var failed by remember { mutableStateOf(startDownload?.third ?: 0) }
    var dlStart by rememberSaveable { mutableStateOf(1) }
    var dlTotal by remember { mutableStateOf(startDownload?.second ?: 0) }
    // Cache validity checks open page files. Never do a 604-file scan while composing.
    var cached by remember(cache) { mutableStateOf<Int?>(null) }
    // حالة التلاوة المسموعة (mp3quran v4): القائمة بتتحمّل مرة واحدة عند فتح الإعدادات.
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var apiReciters by remember { mutableStateOf<List<eg.rafeeq.app.mushaf.Mp3QuranV4.Reciter>>(emptyList()) }
    var recitations by remember { mutableStateOf<List<eg.rafeeq.app.mushaf.Mp3QuranCatalog.Entry>>(emptyList()) }
    var apiReciterCode by remember { mutableStateOf("") }
    var pickedRecitation by remember { mutableStateOf(audio?.catalog?.selectedRecitationCode) }
    var audioBusy by remember { mutableStateOf(false) }
    var audioError by remember { mutableStateOf(false) }
    var audioNote by remember { mutableStateOf("") }
    // The URL the person already said "download anyway" to (21 Dec, Muse). Without it the second press re-ran the
    // same decision and asked again, so on mobile data over 20 MB the download was impossible.
    var audioConfirmedUrl by remember { mutableStateOf<String?>(null) }
    // A counter, not the disk (review item, 25 Dec): `audio.store.state()` does three file stats, and it was being
    // called straight in the composition, so every recomposition of this screen hit the disk for the same answer.
    // The answer is remembered against this counter, and the two places that change the files - the download and the
    // delete - bump it.
    var audioEpoch by remember { mutableStateOf(0) }
    val surah = (resume?.surahNum ?: 1).coerceIn(1, 114)
    LaunchedEffect(settingsOpen, audio) {
        if (!settingsOpen || audio == null || apiReciters.isNotEmpty()) return@LaunchedEffect
        val list = withContext(Dispatchers.IO) {
            (audio.catalog.reciters() as? eg.rafeeq.app.mushaf.Mp3QuranV4.Outcome.Ok)?.value ?: emptyList()
        }
        apiReciters = list
        audioError = list.isEmpty()
    }

    // The download runs page by page through the cache (Worship.jsx startDownload); «إيقاف» ends it, and it
    // ends itself after the last page. Without a cache behind it every page fails and the run stops.
    if (startDownload == null) LaunchedEffect(busy, dlStart, dlTotal) {
        if (!busy) return@LaunchedEffect
        for (pg in dlStart until dlStart + dlTotal) {
            if (!busy) break
            val available = withContext(Dispatchers.IO) { cache.isCached(pg) || cache.download(pg) }
            if (available) done += 1 else failed += 1
        }
        cached = withContext(Dispatchers.IO) { runCatching { cache.cachedPages() }.getOrNull() }
        busy = false
    }

    fun openPage(page: Int) {
        // Navigation is not a read receipt. The reader records only a loaded page.
        onOpenPage?.invoke(page)
    }

    // 2.1 Mushaf pack state: pages auto-download on first opening the
    // Mushaf (this section, or the reader) into app storage — never at app
    // launch (Muse review 2026-12-14). This card shows progress honestly,
    // names the size, and offers retry when incomplete. Never a blank
    // page: downloaded pages are readable while the rest arrive. The
    // NoMushafCache test double never starts a real download from a
    // render test.
    val packContext = androidx.compose.ui.platform.LocalContext.current
    if (cache !== NoMushafCache) {
        LaunchedEffect(Unit) {
            eg.rafeeq.app.mushaf.MushafPackDownloader.startAsync(packContext)
        }
    }
    val packState = eg.rafeeq.app.mushaf.MushafPackDownloader.state.collectAsState().value
    val packDownloading = packState as? eg.rafeeq.app.mushaf.MushafPackDownloader.State.Downloading
    val packIncomplete = packState as? eg.rafeeq.app.mushaf.MushafPackDownloader.State.Incomplete
    val packComplete = packState as? eg.rafeeq.app.mushaf.MushafPackDownloader.State.Complete
    // Verified disk count is authoritative, even when zero. A stale terminal pack
    // Complete(604) must not hide the recovery card for 570 or 0 stored pages.
    val packRunActive = packDownloading != null
    LaunchedEffect(cache, packComplete, packIncomplete, packRunActive) {
        // A failed revalidation cannot certify a previous Complete, nor count as zero.
        cached = withContext(Dispatchers.IO) { runCatching { cache.cachedPages() }.getOrNull() }
    }
    val cardState = eg.rafeeq.app.mushaf.MushafPackLogic.verifiedCard(cached, packRunActive)
    val effectiveCached = cardState.cachedPages
    if (cardState.showDownloadCard) {
        RfCard {
            // The title states what is actually on disk (main, 25 Dec, from a real frame on 09c70b60): it said
            // «المصحف كامل» over a line that said «المحفوظ عندك 529», so the card promised a complete Mushaf with
            // 75 pages missing. The promise belongs to the complete state only; before that the title names the gap.
            // The title may only name a gap when the download is not running: mid-run the disk count is the
            // count from before the run, and naming a gap from it said «ناقص 604» over a bar reading 138 of 604.
            // The progress line below carries the run's own numbers.
            val heading = eg.rafeeq.app.mushaf.MushafPackLogic.cardHeading(
                cardState,
                packDownloading?.let { eg.rafeeq.app.mushaf.MushafPackLogic.RunProgress(it.done, it.total) },
            )
            Text(
                when (heading) {
                    is eg.rafeeq.app.mushaf.MushafPackLogic.CardHeading.Complete ->
                        WorshipChrome.tr("المصحف كامل، أوفلاين بعد أول تحميل")
                    // Nothing on the phone yet is an invitation, not a deficit (29 Dec, studio pass): «ناقص 604 صفحة
                    // من 604» read as a fault on a fresh install. A partial pack still names the pages left.
                    is eg.rafeeq.app.mushaf.MushafPackLogic.CardHeading.Gap -> if (heading.missing >= heading.total)
                        WorshipChrome.tr("حمّل المصحف واقرا من غير نت")
                    else WorshipChrome.tr(
                        "المصحف ناقص {n} صفحة من {total}",
                        mapOf("n" to ltr("${heading.missing}"), "total" to ltr("${heading.total}")),
                    )
                    else -> WorshipChrome.tr("المصحف")
                },
                fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.onCardText
            )
            Spacer(Modifier.height(RafeeqSpacing.xs))
            val downloading = packDownloading
            if (downloading != null) {
                // One line, not a paragraph (independent review, 25 Dec, item 14: the screen opened with a
                // three-line system message). Same facts, same honesty - the pages that arrived are readable and an
                // interrupted download resumes, which is what the bar and the count already say - and no new promise.
                MutedText(
                    WorshipChrome.tr(
                        "بيتحمّل {done} من {total} صفحة",
                        mapOf("done" to ltr("${downloading.done}"), "total" to ltr("${downloading.total}"))
                    )
                )
                Spacer(Modifier.height(RafeeqSpacing.sm))
                val frac = (downloading.done.toFloat() / downloading.total).coerceIn(0f, 1f)
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { frac }, modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = p.brandText, trackColor = p.dividerLine, strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            } else {
                // Same compaction on the idle card. The size belongs to the before-first-download state only
                // (main, 25 Dec): once pages are on disk, what matters is how many are saved, not how big the pack is.
                MutedText(
                    if (effectiveCached == null) {
                        WorshipChrome.tr("عدد الصفحات المحفوظة لسه مش متحقق منه")
                    } else if (effectiveCached > 0) {
                        WorshipChrome.tr(
                            "{total} صفحة أوفلاين · المحفوظ عندك {saved}",
                            mapOf("total" to ltr("604"), "saved" to ltr("$effectiveCached"))
                        )
                    } else {
                        WorshipChrome.tr(
                            "{total} صفحة أوفلاين · حوالي {size} ميجا مرة واحدة",
                            mapOf("total" to ltr("604"), "size" to ltr("80"))
                        )
                    }
                )
                Spacer(Modifier.height(RafeeqSpacing.sm))
                RfButton(
                    if (effectiveCached == null || effectiveCached > 0) WorshipChrome.tr("كمّل تحميل المصحف") else WorshipChrome.tr("تحميل المصحف كاملاً"),
                    enabled = true,
                    onClick = { eg.rafeeq.app.mushaf.MushafPackDownloader.retry(packContext) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    // 2.2 resume card
    RfCard {
        // Worship.jsx:1127 - a small muted label, then the bold place, then what is on disk.
        MutedText(WorshipChrome.tr("استكمال القراءة والتدبر"))
        val r = resume
        // Item 16 (2026-12-09): the resume button opens the saved resume page, or the stored last page when
        // no resume record exists — never page 1 by default. The display label still names الفاتحة · صفحة 1
        // when nothing was read yet, exactly as the web does.
        val resumePage = WirdResumeReader.wirdResumePage(kv, now)
        val lastPage = WirdResumeReader.clampPage(kv.get(WirdResumeReader.PAGE_KEY)).takeIf { it != 0 } ?: 1
        val goPage = resumePage.takeIf { it != 0 } ?: lastPage
        val page = goPage
        val fallbackSurah = WorshipData.SURAHS.getOrNull(MushafIndex.surahForPage(page) - 1)?.name
            ?: WorshipChrome.tr("الفاتحة")
        // Worship.jsx:1130 - with nothing read yet the card still names الفاتحة · صفحة 1; it never shows an
        // empty state, so neither do we.
        // The surah name goes through the dictionary (Gemini review, 24 Dec): the stored and derived names are
        // Arabic, so the English build printed an Arabic word inside an English line. A name the dictionary does
        // not carry stays Arabic, which is the honest fallback for a proper noun.
        val surahLabel = r?.surahName?.takeIf { it.isNotBlank() }
            ?: r?.surahNum?.takeIf { it in 1..114 }?.let { WorshipData.SURAHS.getOrNull(it - 1)?.name }
            ?: fallbackSurah
        Text(WorshipChrome.tr("{surah} · صفحة {page}", mapOf("surah" to WorshipChrome.tr(surahLabel), "page" to ltr("$page"))), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.onCardText)
        Spacer(Modifier.height(RafeeqSpacing.xs))
        MutedText(if (effectiveCached == null) WorshipChrome.tr("عدد الصفحات المحفوظة لسه مش متحقق منه")
            else if (effectiveCached > 0) WorshipChrome.tr("{n} صفحة محفوظة من غير نت", mapOf("n" to ltr("$effectiveCached")))
            else WorshipChrome.tr("حمّل جزءاً للقراءة بدون إنترنت"))
        Spacer(Modifier.height(RafeeqSpacing.sm))
        // Worship.jsx:1134-1136 - the secondary settings action is above the full-width primary action.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            // Tafsir lives inside the reader and its ayah actions. The old
            // Tafsir chip just opened the same page as the primary button,
            // misleadingly promising a different destination.
            // A toggle action, not a selection chip that never reads selected:
            // RfAction carries the open state in fill, border and semantics.
            eg.rafeeq.app.ui.kit.RfAction(
                text = if (settingsOpen) WorshipChrome.tr("إخفاء الإعدادات") else WorshipChrome.tr("الإعدادات والتحميل"),
                onClick = { settingsOpen = !settingsOpen },
                family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                small = true,
                selected = settingsOpen,
            )
        }
        // The primary action gets its own line, the card's full width (main, 25 Dec, from the ten-shot review:
        // «كمّل من هنا» → بعرض الكارت). Inside the FlowRow it was content-width on a wrapped line, so on a 390dp
        // phone it read as a stray chip under two secondary buttons instead of the one thing the card is for.
        // The secondary settings action stays above; this one is not a chip and never wraps.
        Spacer(Modifier.height(RafeeqSpacing.sm))
        RfButton(WorshipChrome.tr("كمّل من هنا"), onClick = { openPage(goPage) }, modifier = Modifier.fillMaxWidth().testTag("mushaf_continue"))
        // Item 13 (2026-12-09): the source line lived inside this card; sources live only in
        // «مصادر المعلومات» in «حسابي» now.
        // Worship.jsx:1140-1147 - reciter select, page field and «فتح», only with the settings open.
        if (settingsOpen) {
            Spacer(Modifier.height(RafeeqSpacing.sm))
            Select(
                value = WorshipData.RECITERS.firstOrNull { it.id == reciter }?.name ?: "",
                items = WorshipData.RECITERS.map { it.name },
                modifier = Modifier.fillMaxWidth()
            ) { i ->
                reciter = WorshipData.RECITERS[i].id
                kv.set("rafeeq_reciter", reciter)
            }
            Spacer(Modifier.height(RafeeqSpacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                OutlinedTextField(
                    value = jump,
                    onValueChange = { jump = it.filter { ch -> ch.isDigit() }.take(3) },
                    modifier = Modifier.width(110.dp),
                    singleLine = true,
                    placeholder = { Text(WorshipChrome.tr("صفحة {n}", mapOf("n" to ltr("1-604"))), fontSize = RafeeqType.caption) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                RfButton(WorshipChrome.tr("فتح"), enabled = jump.toIntOrNull()?.let { it in 1..Khatma.TOTAL_PAGES } == true, onClick = {
                    val n = jump.toIntOrNull()
                    if (n != null && n in 1..Khatma.TOTAL_PAGES) { jump = ""; openPage(n) }
                })
            }
        }
    }

    // 2.5 download block (Worship.jsx:1151-1182)
    if (settingsOpen) {
        Spacer(Modifier.height(RafeeqSpacing.sm))
        RfCard {
            Text(WorshipChrome.tr("التحميل مرة واحدة للقراءة بدون إنترنت — لو اتقطع يكمّل من حيث وقف"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.onCardText)
            Spacer(Modifier.height(RafeeqSpacing.xs))
            Text(if (effectiveCached == null) WorshipChrome.tr("عدد الصفحات المحفوظة لسه مش متحقق منه")
                else WorshipChrome.tr("{cached} / {total} صفحة محفوظة", mapOf("cached" to ltr("$effectiveCached"), "total" to ltr("604"))),
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
            Spacer(Modifier.height(RafeeqSpacing.sm))
            // One column, full width (P3 item 13): the wrapping row made the
            // juz select and the two download buttons compete for one line
            // and wrap at different points per width/font. Stacked, each
            // control owns its line in the order it is used.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                Select(
                    value = WorshipChrome.tr("الجزء {n}", mapOf("n" to (juz))),
                    items = (1..30).map { WorshipChrome.tr("الجزء {n}", mapOf("n" to (it))) },
                    modifier = Modifier.fillMaxWidth()
                ) { i -> juz = i + 1 }
                RfButton(WorshipChrome.tr("تحميل الجزء"), modifier = Modifier.fillMaxWidth(), enabled = !busy && !packRunActive, onClick = {
                    val start = MushafTables.JUZ_START_PAGES[juz - 1]
                    val end = if (juz < 30) MushafTables.JUZ_START_PAGES[juz] - 1 else Khatma.TOTAL_PAGES
                    dlStart = start; dlTotal = end - start + 1; done = 0; failed = 0
                    busy = true
                })
                RfButton(WorshipChrome.tr("تحميل المصحف كاملاً"), modifier = Modifier.fillMaxWidth(), enabled = !busy && !packRunActive, onClick = { dlStart = 1; dlTotal = Khatma.TOTAL_PAGES; done = 0; failed = 0; busy = true })
                if (busy) RfButtonSecondary(WorshipChrome.tr("إيقاف"), modifier = Modifier.fillMaxWidth(), onClick = { busy = false })
            }
            if (dlTotal > 0) {
                Spacer(Modifier.height(8.dp))
                val frac = (done.toFloat() / dlTotal).coerceIn(0f, 1f)
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { frac }, modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = p.brandText, trackColor = p.dividerLine, strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                Spacer(Modifier.height(RafeeqSpacing.xs))
                MutedText(WorshipChrome.tr("اتحمّل {done} من {total} صفحة", mapOf("done" to ltr("$done"), "total" to ltr("$dlTotal"))) + if (failed > 0) " " + WorshipChrome.tr("(تعذر {n})", mapOf("n" to ltr("$failed"))) else "")
            }
        }
    }

    // 2.55 التلاوة المسموعة (mp3quran v4، أحمد ٢١ ديسمبر): نفس شكل كارت التحميل — اختيار القارئ من
    // الكتالوج الحيّ، وتنزيل صوت السورة الحالية أو مسحه، مع الحجم قبل التنزيل وقاعدة الواي فاي.
    if (settingsOpen && audio != null) {
        Spacer(Modifier.height(RafeeqSpacing.sm))
        RfCard {
            Text(WorshipChrome.tr("التلاوة المسموعة — القارئ"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.onCardText)
            Spacer(Modifier.height(RafeeqSpacing.xs))
            // No technical source name in the card (P3 item 14): «mp3quran»
            // read as a raw Latin token inside the Arabic line and broke its
            // alignment; source names live in «مصادر المعلومات» in «حسابي»
            // (Ahmed's sources rule). The line says what the person gets,
            // full width so it aligns with the title above it in AR and EN.
            MutedText(WorshipChrome.tr("تلاوة متصلة للسورة مع تظليل الآية"), Modifier.fillMaxWidth())
            Spacer(Modifier.height(RafeeqSpacing.sm))
            if (apiReciters.isEmpty()) {
                MutedText(if (audioError) WorshipChrome.tr("تعذر تحميل قائمة القراء") else WorshipChrome.tr("بيتم تحميل القائمة…"))
            } else {
                Select(
                    value = apiReciters.firstOrNull { it.code == apiReciterCode }?.nameAr ?: "",
                    placeholder = WorshipChrome.tr("اختر القارئ"),
                    items = apiReciters.map { it.nameAr },
                    modifier = Modifier.fillMaxWidth()
                ) { i ->
                    val picked = apiReciters[i]
                    apiReciterCode = picked.code
                    recitations = emptyList()
                    pickedRecitation = null
                    audioError = false
                    scope.launch {
                        val list = withContext(Dispatchers.IO) {
                            (audio.catalog.recitationsOf(picked.code) as? eg.rafeeq.app.mushaf.Mp3QuranV4.Outcome.Ok)?.value ?: emptyList()
                        }
                        recitations = list
                        list.firstOrNull { it.playable }?.let {
                            pickedRecitation = it.recitationCode
                            audio.catalog.selectedRecitationCode = it.recitationCode
                        }
                        if (list.none { it.playable }) audioError = true
                    }
                }
                val playable = recitations.filter { it.playable }
                if (playable.size > 1) {
                    Spacer(Modifier.height(RafeeqSpacing.xs))
                    Select(
                        value = playable.firstOrNull { it.recitationCode == pickedRecitation }?.let { e -> e.riwayahNameAr?.takeIf { it.isNotBlank() } ?: e.nameAr } ?: "",
                        placeholder = WorshipChrome.tr("الرواية"),
                        items = playable.map { e -> e.riwayahNameAr?.takeIf { it.isNotBlank() } ?: e.nameAr },
                        modifier = Modifier.fillMaxWidth()
                    ) { i ->
                        pickedRecitation = playable[i].recitationCode
                        audio.catalog.selectedRecitationCode = playable[i].recitationCode
                        audioNote = ""
                    }
                }
            }
            Spacer(Modifier.height(RafeeqSpacing.sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                val code = pickedRecitation
                val st = remember(code, surah, audioEpoch) {
                    if (code == null) eg.rafeeq.app.mushaf.SurahAudioStore.State.Missing else audio.store.state(code, surah)
                }
                if (st is eg.rafeeq.app.mushaf.SurahAudioStore.State.Ready) {
                    RfButtonSecondary(WorshipChrome.tr("مسح صوت السورة"), enabled = !audioBusy, onClick = {
                        scope.launch {
                            audioBusy = true
                            val gone = withContext(Dispatchers.IO) { audio.store.delete(code!!, surah) }
                            audioNote = if (gone) WorshipChrome.tr("اتمسح من الجهاز") else WorshipChrome.tr("مقدرتش أمسح الملف — جرّب تاني")
                            if (gone) audioEpoch++
                            audioBusy = false
                        }
                    })
                } else {
                    RfButton(
                        if (audioBusy) WorshipChrome.tr("بيتنزّل…") else WorshipChrome.tr("تحميل صوت السورة"),
                        enabled = !audioBusy && code != null,
                        onClick = {
                            val chosen = code ?: return@RfButton
                            scope.launch {
                                audioBusy = true
                                audioNote = ""
                                val url = withContext(Dispatchers.IO) {
                                    (audio.api.surahAudio(chosen, surah) as? eg.rafeeq.app.mushaf.Mp3QuranV4.Outcome.Ok)?.value?.url
                                }
                                if (url == null) {
                                    audioNote = WorshipChrome.tr("مفيش صوت للسورة دي عند القارئ ده")
                                    audioBusy = false
                                    return@launch
                                }
                                val size = withContext(Dispatchers.IO) {
                                    eg.rafeeq.app.mushaf.HttpRangeSizeProbe().sizeBytes(url)
                                }
                                val unmetered = isUnmeteredConnection(context)
                                val decision = eg.rafeeq.app.mushaf.DownloadPolicy.decide(size, unmetered)
                                val confirmed = audioConfirmedUrl == url
                                when (if (confirmed) eg.rafeeq.app.mushaf.DownloadPolicy.Decision.START else decision) {
                                    eg.rafeeq.app.mushaf.DownloadPolicy.Decision.START -> {
                                        audioConfirmedUrl = null
                                        val timings = withContext(Dispatchers.IO) { audio.api.ayahTimingsJson(chosen, surah) }
                                        val result = withContext(Dispatchers.IO) {
                                            audio.store.download(chosen, surah, url, timings ?: "", audio.http)
                                        }
                                        audioNote = when (result) {
                                            is eg.rafeeq.app.mushaf.SurahAudioStore.SaveResult.Saved ->
                                                WorshipChrome.tr("اتحمّل · {size}", mapOf("size" to eg.rafeeq.app.mushaf.DownloadPolicy.formatSize(result.bytes)))
                                            is eg.rafeeq.app.mushaf.SurahAudioStore.SaveResult.Failed -> result.reason
                                            eg.rafeeq.app.mushaf.SurahAudioStore.SaveResult.Cancelled -> WorshipChrome.tr("اتلغى")
                                        }
                                        if (result is eg.rafeeq.app.mushaf.SurahAudioStore.SaveResult.Saved) audioEpoch++
                                        audioBusy = false
                                    }
                                    else -> {
                                        // مقاس معروف/مش معروف على بيانات: بنقوله الحجم ونسيبه هو يقرر.
                                        audioConfirmedUrl = url
                                        audioNote = if (size != null) {
                                            WorshipChrome.tr("الحجم {size} — اضغط تاني للتنزيل على البيانات", mapOf("size" to eg.rafeeq.app.mushaf.DownloadPolicy.formatSize(size)))
                                        } else {
                                            WorshipChrome.tr("المصدر مش بيقول الحجم — اضغط تاني للتنزيل")
                                        }
                                        audioBusy = false
                                    }
                                }
                            }
                        })
                }
            }
            if (audioNote.isNotBlank()) {
                Spacer(Modifier.height(RafeeqSpacing.xs))
                MutedText(audioNote)
            }
        }
    }

    // 2.6 bookmarks (Worship.jsx:1184-1191) + the person's own name for each one. The label is theirs: «ورد الفجر»
    // on page 42 says more than «صفحة 42» ever will, and it lives beside the synced bookmark pages rather than inside
    // them, so the bookmark schema the web writes stays exactly as it is (main, 29 Dec 2026).
    if (bookmarks.isNotEmpty()) {
        var labels by remember(bookmarksVersion) { mutableStateOf(BookmarkLabelsStore.read(services.store)) }
        var editingPage by remember { mutableStateOf<Int?>(null) }
        var editText by remember { mutableStateOf("") }
        Spacer(Modifier.height(RafeeqSpacing.sm))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { MutedText(WorshipChrome.tr("علامات مرجعية:")) }
            RfButtonSecondary(
                text = WorshipChrome.tr("تسمية علامة"),
                onClick = {
                    val first = bookmarks.first()
                    editingPage = first
                    editText = labels[first].orEmpty()
                },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            bookmarks.forEach { page ->
                val tag = labels[page]
                val chipText = if (tag.isNullOrEmpty()) {
                    WorshipChrome.tr("صفحة {n}", mapOf("n" to ltr("$page")))
                } else {
                    WorshipChrome.tr("{label} · ص {n}", mapOf("label" to tag, "n" to ltr("$page")))
                }
                RfChip(chipText, selected = false, onClick = { openPage(page) })
            }
        }
        val targetPage = editingPage
        if (targetPage != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { editingPage = null },
                title = { Text(WorshipChrome.tr("تسمية علامة مرجعية")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            bookmarks.forEach { pg ->
                                val tag = labels[pg]
                                val chip = if (tag.isNullOrEmpty()) {
                                    WorshipChrome.tr("صفحة {n}", mapOf("n" to ltr("$pg")))
                                } else {
                                    WorshipChrome.tr("{label} · ص {n}", mapOf("label" to tag, "n" to ltr("$pg")))
                                }
                                RfChip(chip, selected = pg == targetPage) {
                                    editingPage = pg
                                    editText = labels[pg].orEmpty()
                                }
                            }
                        }
                        OutlinedTextField(
                            value = editText,
                            onValueChange = { if (it.length <= BookmarkLabelsStore.MAX_LABEL_LEN) editText = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(WorshipChrome.tr("اسم العلامة (مثل: ورد الفجر)")) },
                            colors = rfFieldColors(),
                        )
                    }
                },
                confirmButton = {
                    eg.rafeeq.app.ui.kit.RfAction(WorshipChrome.tr("حفظ"), onClick = {
                        labels = BookmarkLabelsStore.setLabel(services.store, targetPage, editText)
                        editingPage = null
                    }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Primary, small = true)
                },
                dismissButton = {
                    eg.rafeeq.app.ui.kit.RfAction(WorshipChrome.tr("إلغاء"), onClick = { editingPage = null }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true)
                },
            )
        }
    }

    // 2.7 quick jump (Worship.jsx:1198-1225): a title, a surah select, a juz select, a search field, and
    // the matching surahs only once something is typed.
    Spacer(Modifier.height(RafeeqSpacing.sm))
    RfCard {
        Text(WorshipChrome.tr("انتقال سريع للسورة أو الجزء أو الصفحة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.onCardText)
        Spacer(Modifier.height(RafeeqSpacing.sm))
        Select(
            value = "", placeholder = WorshipChrome.tr("اختر السورة للفتح مباشرة..."),
            items = WorshipData.SURAHS.map { s ->
                val pg = MushafIndex.SURAH_START_PAGES.getOrNull(s.number - 1) ?: 1
                ltr("${s.number}") + ". " + WorshipChrome.tr("{name} ({place} · ص {page})", mapOf("name" to s.name, "place" to s.place, "page" to ltr("$pg")))
            },
            modifier = Modifier.fillMaxWidth()
        ) { i -> openPage(MushafIndex.SURAH_START_PAGES.getOrNull(i) ?: 1) }
        Spacer(Modifier.height(RafeeqSpacing.sm))
        Select(
            value = "", placeholder = WorshipChrome.tr("اختر الجزء (1 – 30)..."),
            items = MushafTables.JUZ_START_PAGES.mapIndexed { i, pg -> WorshipChrome.tr("الجزء {n} (ص {p})", mapOf("n" to ltr("${i + 1}"), "p" to ltr("$pg"))) },
            modifier = Modifier.fillMaxWidth()
        ) { i -> openPage(MushafTables.JUZ_START_PAGES[i]) }
        Spacer(Modifier.height(RafeeqSpacing.sm))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(WorshipChrome.tr("أو ابحث باسم السورة..."), fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        if (query.trim().isNotEmpty()) {
            Spacer(Modifier.height(RafeeqSpacing.sm))
            val matches = WorshipData.SURAHS.filter { normalizeArabicSearch(it.name).contains(normalizeArabicSearch(query.trim())) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), maxItemsInEachRow = 2) {
                matches.forEach { s ->
                    val pg = MushafIndex.SURAH_START_PAGES.getOrNull(s.number - 1) ?: 1
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.row)).border(1.dp, p.line, RoundedCornerShape(RafeeqRadius.row))
                            .clickable { openPage(pg) }.padding(horizontal = RafeeqSpacing.md, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            ltr("${s.number}") + ". ${s.name}",
                            modifier = Modifier.weight(1f).padding(end = RafeeqSpacing.sm),
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                            fontWeight = FontWeight.Bold, color = p.onCardText,
                            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(WorshipChrome.tr("ص {n}", mapOf("n" to ltr("$pg"))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.onCardText.copy(alpha = 0.6f), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** A native stand-in for the legacy <select>: the same outlined field the listen tab uses. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun Select(value: String, items: List<String>, modifier: Modifier = Modifier, placeholder: String = "", onPick: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    androidx.compose.material3.ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = value, onValueChange = {}, readOnly = true,
            placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder, fontSize = RafeeqType.caption) }) else null,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption),
            trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEachIndexed { i, label ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(label, fontSize = RafeeqType.body) }, onClick = { open = false; onPick(i) })
            }
        }
    }
}


