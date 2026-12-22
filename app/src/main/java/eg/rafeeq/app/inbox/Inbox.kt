package eg.rafeeq.app.inbox

import eg.rafeeq.app.i18n.HomeProfileChrome
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.mutedText
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** One inbox entry. Times are epoch seconds, the shape tsSecs produces from the legacy timestamps. */
data class InboxMsg(
    val id: String, val title: String, val body: String, val tsSeconds: Long?,
    val from: String = "", val targetTab: String = "", val postId: String = "", val commentId: String = "", val kind: String = "",
) {
    /** App.jsx Inbox: a row is tappable when it points at a post, a tab, or comes from community. */
    val actionable: Boolean get() = postId.isNotEmpty() || targetTab.isNotEmpty() || from.startsWith("community")
}

/**
 * The line under a row that says what a tap does. Legacy renders one hint for every actionable row, «اضغط لفتح
 * المشاركة», but a row can open a tab rather than a post, and a hint that names the wrong destination is the UI
 * saying something untrue. The hint follows the destination, not the row type.
 */
object InboxHint {
    fun forMsg(m: InboxMsg): String = when {
        m.postId.isNotEmpty() -> HomeProfileChrome.tr("اضغط لفتح المشاركة ←") // the tap deep-links to this post (and comment) in the community
        m.targetTab.isNotEmpty() -> HomeProfileChrome.tr("اضغط لفتح القسم ←")
        m.from.startsWith("community") -> HomeProfileChrome.tr("اضغط لفتح المجتمع ←")
        else -> ""
    }
}

/**
 * App.jsx tAgo: «دلوقتي», «12 د», «3 س», otherwise the day in words.
 *
 * The old tail printed dd/MM/yyyy. Main's written decision (19 Dec): the app writes dates in the Arabic
 * month shape the app already owns (DateFormat.ar, «4 ديسمبر 2026»), Latin numerals only, and the website
 * keeps its own numeric format because it is a different surface. 04/12 reads as April to half the people
 * who see it, and two shapes of one day on two screens of one app was a Muse finding.
 */
object InboxAgo {
    fun label(tsSeconds: Long?, nowSeconds: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        if (tsSeconds == null || tsSeconds == 0L) return ""
        val d = nowSeconds - tsSeconds
        return when {
            d < 60 -> HomeProfileChrome.tr("دلوقتي")
            d < 3600 -> HomeProfileChrome.tr("{n} د", mapOf("n" to d / 60))
            d < 86400 -> HomeProfileChrome.tr("{n} س", mapOf("n" to d / 3600))
            else -> {
                val d = Instant.ofEpochSecond(tsSeconds).atZone(zone).toLocalDate()
                eg.rafeeq.app.transit.DateFormat.ar(
                    "%04d-%02d-%02d".format(java.util.Locale.US, d.year, d.monthValue, d.dayOfMonth),
                )
            }
        }
    }
}

/** The legacy keys: the inbox list and the ids already seen. */
object InboxStore {
    const val KEY = "rfq_inbox"
    const val SEEN_KEY = "rfq_seen_inbox"

    /**
     * The inbox as it really stands: absent, readable, or broken. The plain [load] answered "empty" to a corrupt
     * document, which the screen then printed as «مفيش رسائل أو إشعارات دلوقتي» - a fact about a list it never read.
     */
    fun loadState(store: KeyValueStore): eg.rafeeq.app.storage.Stored<List<InboxMsg>> =
        eg.rafeeq.app.storage.StoredRead.read(store, KEY) { raw ->
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                if (id.isEmpty()) return@mapNotNull null
                InboxMsg(
                    id = id, title = o.optString("title"), body = o.optString("body"),
                    tsSeconds = o.opt("ts")?.let { v -> if (v is Number) v.toLong() else v.toString().toLongOrNull() },
                    from = o.optString("from"), targetTab = o.optString("targetTab"),
                    postId = o.optString("postId"), commentId = o.optString("commentId"), kind = o.optString("kind"),
                )
            }
        }

    fun load(store: KeyValueStore): List<InboxMsg> = eg.rafeeq.app.storage.StoredRead.valueOrEmpty(loadState(store))


    fun save(store: KeyValueStore, msgs: List<InboxMsg>) {
        val a = JSONArray()
        msgs.forEach { m ->
            a.put(JSONObject().put("id", m.id).put("title", m.title).put("body", m.body).put("ts", m.tsSeconds ?: 0L)
                .put("from", m.from).put("targetTab", m.targetTab).put("postId", m.postId).put("commentId", m.commentId).put("kind", m.kind))
        }
        store.set(KEY, a.toString())
    }

    fun seen(store: KeyValueStore): Set<String> = try {
        val a = JSONArray(store.get(SEEN_KEY) ?: "[]")
        (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } }.toSet()
    } catch (e: Exception) { emptySet() }

    fun unread(msgs: List<InboxMsg>, seen: Set<String>) = msgs.count { it.id !in seen }

    fun markSeen(store: KeyValueStore, msgs: List<InboxMsg>) {
        if (msgs.isEmpty()) return
        store.set(SEEN_KEY, JSONArray((seen(store) + msgs.map { it.id }).toList()).toString())
    }
}

/** App.jsx 909-927: the inbox card, its rows and the empty state. */
@Composable
fun InboxBody(msgs: List<InboxMsg>, nowSeconds: Long, onOpenMsg: (InboxMsg) -> Unit = {}, zone: ZoneId = ZoneId.systemDefault(), broken: Boolean = false) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) Color.White else p.nile
    val sub = p.mutedText
    val bodyColor = p.mutedText
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(RafeeqRadius.sheet), color = p.cardSurface, shadowElevation = 1.dp) {
        Column(Modifier.padding(16.dp)) {
            Text(HomeProfileChrome.tr("رسائل وإشعارات من رفيق"), Modifier.padding(bottom = 12.dp), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
            if (msgs.isNotEmpty()) {
                msgs.forEachIndexed { i, m ->
                    // Inset to the row's own content edge (8dp), not the card edge.
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 8.dp), color = p.dividerLine)
                    Row(Modifier.fillMaxWidth().let { if (m.actionable) it.clickable { onOpenMsg(m) } else it }
                        .padding(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(m.title, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, color = ink)
                            Text(m.body, Modifier.padding(top = 2.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = bodyColor)
                            val meta = listOf(InboxAgo.label(m.tsSeconds, nowSeconds, zone), InboxHint.forMsg(m))
                                .filter { it.isNotEmpty() }.joinToString(" · ")
                            if (meta.isNotEmpty()) Text(meta, Modifier.padding(top = 2.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = sub)
                        }
                        // Forward chevron follows the layout: left in Arabic, right in English - never fixed.
                        if (m.actionable) Icon(
                            painterResource(if (LocalLayoutDirection.current == LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right),
                            null, Modifier.padding(top = 2.dp).size(20.dp), tint = p.brandText,
                        )
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(RafeeqRadius.row)).background(if (dark) p.night else p.paper), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.rf_bell), null, Modifier.size(20.dp), tint = if (dark) p.mint else p.brand)
                    }
                    Text(
                        if (broken) HomeProfileChrome.tr("الإشعارات المحفوظة على الجهاز مش قابلة للقراءة. مش معناها إن مفيش رسائل، معناها إننا مش قادرين نقراها.")
                        else HomeProfileChrome.tr("مفيش رسائل أو إشعارات دلوقتي."),
                        fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink
                    )
                    // max-w-[36ch] at 12sp: 36 * ~0.55em ≈ 19.8em ≈ 238dp.
                    // «هتلاقي هنا …» promises a list the screen could not read: when the store is broken the line
                    // says what to do instead of what the person would find (main, 20 Dec).
                    // السطر اللي كان بيقول «هتلاقي هنا تنبيهات المواقيت…» اتشال (21 Dec): في حالة فاضية
                    // بيعِد بليستة مش موجودة. حالة القراءة المكسورة بس هي اللي ليها سطر، لأنه بيقول يتعمل إيه.
                    if (broken) Text(
                        HomeProfileChrome.tr("جرّب تقفل التطبيق وتفتحه تاني، ولو فضلت كده ابعتلنا من الدعم."),
                        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = sub, modifier = Modifier.widthIn(max = 238.dp)
                    )
                }
            }
        }
    }
}
