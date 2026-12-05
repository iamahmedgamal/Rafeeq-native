package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.worship.*

/** Page files and the offline store. The live implementation writes and reads the page images; until it exists nothing is cached. */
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
@Composable
fun MushafScreen(services: AppServices, onOpenPage: ((Int) -> Unit)? = null, cache: MushafCache = NoMushafCache) {
    val kv = remember { KvWorship(services.store) }
    val p = LocalRafeeq.current
    val now = services.clock()
    var resume by remember { mutableStateOf(WirdResumeReader.readWirdResume(kv, now)) }
    var bookmarks by remember { mutableStateOf(WirdResumeReader.readBookmarks(kv)) }
    var settingsOpen by remember { mutableStateOf(false) }
    var reciter by remember { mutableStateOf(kv.get("rafeeq_reciter") ?: WorshipData.RECITERS.first().id) }
    var jump by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var juz by remember { mutableStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }
    var failed by remember { mutableStateOf(0) }
    var cached by remember { mutableStateOf(cache.cachedPages()) }

    fun openPage(page: Int) {
        val surahNum = MushafIndex.surahForPage(page)
        val name = WorshipData.SURAHS.getOrNull(surahNum - 1)?.name
        WirdResumeReader.markWirdRead(kv, page, surahNum, name, now)
        resume = WirdResumeReader.readWirdResume(kv, now)
        bookmarks = WirdResumeReader.readBookmarks(kv)
        onOpenPage?.invoke(page)
    }

    // 2.1 offline banner, hidden once anything is cached or a download runs
    if (cached == 0 && !busy) {
        RfCard {
            MutedText("المصحف كامل، أوفلاين بعد أول تحميل")
            Spacer(Modifier.height(6.dp))
            RfButton("تحميل المصحف كاملاً", onClick = { busy = true })
        }
        Spacer(Modifier.height(10.dp))
    }

    // 2.2 resume card
    RfCard {
        SectionTitle("استكمال القراءة والتدبر")
        val r = resume
        if (r != null) {
            Text("${r.surahName} · صفحة ${r.page}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = onInk())
        } else {
            MutedText("لسه ما بدأتش القراءة")
        }
        Spacer(Modifier.height(4.dp))
        MutedText(if (cached > 0) "$cached صفحة محفوظة أوفلاين" else "حمّل جزءاً للقراءة بدون إنترنت")
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("التفسير الميسر", if (settingsOpen) "إخفاء الإعدادات" else "إعدادات والتحميل")) { label ->
                RfChip(label, selected = false, onClick = {
                    if (label.endsWith("الإعدادات")) settingsOpen = !settingsOpen
                })
            }
        }
        if (r != null) {
            Spacer(Modifier.height(8.dp))
            RfButton("كمّل من هنا", onClick = { openPage(r.page) })
        }
    }

    Spacer(Modifier.height(8.dp))
    // 2.3 source line
    MutedText("المصدر: مصحف المدينة المنورة · ${WorshipData.SOURCE}")

    // 2.4 tools row
    Spacer(Modifier.height(8.dp))
    RfCard {
        MutedText("القارئ")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(WorshipData.RECITERS) { rec ->
                RfChip(rec.name, selected = reciter == rec.id, onClick = {
                    reciter = rec.id
                    kv.set("rafeeq_reciter", rec.id)
                })
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = jump,
                onValueChange = { jump = it.filter { ch -> ch.isDigit() }.take(3) },
                modifier = Modifier.width(90.dp),
                singleLine = true,
                placeholder = { Text("صفحة", fontSize = 13.sp) }
            )
            Spacer(Modifier.width(8.dp))
            RfButton("فتح", onClick = {
                val page = jump.toIntOrNull()
                if (page != null && page in 1..Khatma.TOTAL_PAGES) openPage(page)
            })
        }
    }

    // 2.5 download block
    if (settingsOpen) {
        Spacer(Modifier.height(8.dp))
        RfCard {
            MutedText("الجزء")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items((1..30).toList()) { j -> RfChip("$j", selected = juz == j, onClick = { juz = j }) }
            }
            Spacer(Modifier.height(8.dp))
            if (busy) {
                RfButton("إيقاف", onClick = { busy = false })
            } else {
                RfButton("تحميل الجزء", onClick = { busy = true })
            }
            Spacer(Modifier.height(6.dp))
            RfButton("تحميل المصحف كاملاً", onClick = { busy = true })
            if (done > 0 || failed > 0) {
                Spacer(Modifier.height(6.dp))
                val total = if (juz in 1..30) 20 else Khatma.TOTAL_PAGES
                MutedText("تم تحميل $done من $total صفحة" + if (failed > 0) " (تعذر $failed)" else "")
            }
        }
    }

    // 2.6 bookmarks
    if (bookmarks.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        MutedText("علامات مرجعية:")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(bookmarks) { page -> RfChip("صفحة $page", selected = false, onClick = { openPage(page) }) }
        }
    }

    // 2.7 quick jump
    Spacer(Modifier.height(8.dp))
    RfCard {
        SectionTitle("روح لسورة")
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("أو ابحث باسم السورة...", fontSize = 13.sp) }
        )
        Spacer(Modifier.height(6.dp))
        val matches = WorshipData.SURAHS.filter { query.isBlank() || it.name.contains(query) }
        if (matches.isEmpty()) {
            EmptyState("مفيش سورة بالاسم ده")
        } else {
            for (s in matches) {
                val page = MushafIndex.SURAH_START_PAGES.getOrNull(s.number - 1) ?: 1
                Row(
                    Modifier.fillMaxWidth().clickable { openPage(page) }.padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(ltr("${s.number}") + ". ${s.name} (${s.ayahs} · ص $page)", fontSize = 13.sp, color = onInk())
                    Text("فتح", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = onAccent())
                }
            }
        }
    }
}

/** Text colour that reads on both themes: the palette's ink on paper, its paper on night. */
@androidx.compose.runtime.Composable
private fun onInk(): androidx.compose.ui.graphics.Color {
    val p = LocalRafeeq.current
    return if (LocalIsDark.current) p.paper else p.ink
}

/** Accent that keeps contrast in the dark theme. */
@androidx.compose.runtime.Composable
private fun onAccent(): androidx.compose.ui.graphics.Color {
    val p = LocalRafeeq.current
    return if (LocalIsDark.current) p.brandLight else p.brand
}
