package eg.rafeeq.app.community.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

private fun JMap.s(k: String) = Js.str(this[k]).let { if (this[k] == null) "" else it }
private fun JMap.n(k: String) = Js.number(this[k]).let { if (it.isNaN()) 0.0 else it }

/** Relative time, port of CommunityTime (Arabic). `nowMs` is injected for tests; created/edited are epoch millis or null. */
fun communityRelTime(thenMs: Double, nowMs: Double): String {
    val mins = maxOf(0.0, Math.round((nowMs - thenMs) / 60000.0).toDouble()).toInt()
    return when {
        mins < 1 -> "دلوقتي"
        mins < 60 -> "من $mins دقيقة"
        mins < 1440 -> "من ${mins / 60} ساعة"
        mins < 10080 -> "من ${mins / 1440} يوم"
        else -> java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.ENGLISH).format(java.util.Date(thenMs.toLong()))
    }
}

/** Read-only feed slice of legacy Community.jsx (compose, comments, votes, bookmarks, moderation, profile modal NOT ported yet). */
@Composable fun CommunityFeedScreen(nav: Nav, services: AppServices, repo: CommunityRepository, nowMs: () -> Double = { System.currentTimeMillis().toDouble() }) {
    val health = services.flags.healthFeatures
    var posts by remember { mutableStateOf<List<JMap>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }; var more by remember { mutableStateOf(false) }; var error by remember { mutableStateOf("") }
    var room by remember { mutableStateOf("all") }; var sort by remember { mutableStateOf("latest") }
    var reload by remember { mutableStateOf(0) }; var afterId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload) {
        loading = true; error = ""
        val page = repo.loadFeed(afterId)
        if (page.errorCode != null) error = FeedError.text(page.errorCode) else { posts = if (afterId == null) page.posts else SavedPosts.merge(posts, page.posts); more = page.hasMore }
        loading = false
    }
    val visible = Rooms.filter(posts, room).filterNotNull().let { l -> if (sort == "helpful") l.sortedByDescending { it.n("likesCount") } else l }
    ScreenScaffold("المجتمع", nav) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { RfChip("الكل", room == "all") { room = "all" } }
                items(CommunityData.ROOMS) { r -> RfChip(r.label, room == r.id) { room = r.id } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                RfChip("الأحدث", sort == "latest") { sort = "latest" }; RfChip("الأكثر فائدة", sort == "helpful") { sort = "helpful" }
                Spacer(Modifier.weight(1f)); RfChip("تحديث", false) { afterId = null; reload++ }
            }
            if (loading && posts.isEmpty()) LoadingState()
            if (error.isNotEmpty()) ErrorState(error, onRetry = { reload++ })
            if (!loading && error.isEmpty() && visible.isEmpty()) EmptyState("لسه مفيش مشاركات", null)
            visible.forEach { p -> PostCard(p, health, nowMs()) }
            if (more && !loading) RfButton("تحميل المزيد", { afterId = posts.lastOrNull()?.s("id"); reload++ })
        }
    }
}

@Composable private fun PostCard(p: JMap, health: Boolean, now: Double) {
    val pal = LocalRafeeq.current; val dark = LocalIsDark.current
    val tier = CommunityProfile.tierForPoints(p["authorPoints"] ?: 0.0)
    val official = p["isOfficialRafeeq"] == true
    val tag = CommunityData.POST_TAGS.firstOrNull { it.id == (p.s("tag").ifEmpty { "question" }) } ?: CommunityData.POST_TAGS[0]
    val border = if (p["pinned"] == true) pal.brass else if (dark) pal.nightLine else pal.line
    RfCard(Modifier.border(1.dp, border, RoundedCornerShape(24.dp))) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarView(p.s("authorAvatar"), p.s("authorFrame"), official, p["authorIsPro"] == true, "sm")
            Column(Modifier.weight(1f)) {
                Text(p.s("authorName"), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) Color.White else pal.nile)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (p.s("authorUsername").isNotEmpty()) Text("@${p.s("authorUsername")}", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    if (!official) { RankInsignia(tier.id, 18.dp); Text("${tier.label} · ${CommunityProfile.formatPoints(p["authorPoints"] ?: 0.0)} نقطة", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pal.brand) }
                    if (p["pinned"] == true) Text("مثبت", fontSize = 12.sp, color = Color(0xFF92400E))
                    if (p["locked"] == true) Text("مغلق", fontSize = 12.sp, color = Color(0xFF334155))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p["createdAtMs"]?.let { Text(communityRelTime(Js.number(it), now), fontSize = 12.sp, color = Color(0xFF475569)) }
                    p["editedAtMs"]?.let { Text("اتعدّل " + communityRelTime(Js.number(it), now), fontSize = 12.sp, color = Color(0xFF475569)) }
                }
            }
            Text("#${tag.label}", Modifier.clip(RoundedCornerShape(6.dp)).background(pal.brand.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pal.brand)
        }
        if (p.s("title").isNotEmpty()) Text(p.s("title"), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) Color.White else pal.nile)
        val parts = Usernames.mentions(p.s("body")).parts
        Text(buildAnnotatedString { parts.forEach { part -> if (part.handle != null) withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = pal.brand, background = pal.brand.copy(alpha = 0.15f))) { append(part.text) } else append(part.text) } },
            fontSize = 12.sp, lineHeight = 24.sp, color = if (dark) Color(0xFFCBD5E1) else Color(0xFF475569))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("👍 ${p.n("likesCount").toInt()}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
            Text("💬 ${p.n("commentsCount").toInt()}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
        }
    }
}
