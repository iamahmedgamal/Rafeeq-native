package eg.rafeeq.app.community.ui

import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.*
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius

private fun JMap.s(k: String) = if (this[k] == null) "" else Js.str(this[k])
private fun JMap.n(k: String) = Js.number(this[k]).let { if (it.isNaN()) 0.0 else it }

/**
 * Community profile sheet, port of the legacy profile modal (Community.jsx 1104-1145): avatar and frame,
 * name with the Pro pill, username, rank pill with points, the three counters, earned badges and the last posts.
 * Content only: the host draws the scrim and decides when it opens, so it can be shot on its own.
 * Not ported here: block and report actions from the report sheet, and the cosmetics studio assets.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun ProfileSheet(profile: JMap?, health: Boolean, onClose: () -> Unit) {
    val pal = LocalRafeeq.current; val dark = LocalIsDark.current
    val ink = if (dark) Color.White else pal.nile
    val sub = pal.subtle
    RfCard(Modifier.fillMaxWidth()) {
        if (profile == null) { LoadingState(); return@RfCard }
        val tier = CommunityProfile.tierForPoints(profile["points"] ?: 0.0)
        val pro = profile["isPro"] == true
        val official = IdentityBadge.profile(profile) == IdentityBadge.OFFICIAL
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            AvatarView(profile.s("avatarId"), profile.s("frameId").ifEmpty { "default" }, official, pro, "lg")
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(profile.s("displayName").ifEmpty { CommunityChrome.tr("مستخدم رفيق") }, Modifier.weight(1f, fill = false), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    // A badge, so its corners are a capsule on purpose (main, 22 Dec): a short badge with square
                    // corners reads as a rectangle that lost its shape. small is the chip step.
                    if (health && pro && !official) Text("PRO", Modifier.clip(RoundedCornerShape(RafeeqRadius.small)).background(pal.nile).padding(horizontal = 4.dp, vertical = 1.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brass, maxLines = 1, softWrap = false)
                }
                IdentityBadgeView(IdentityBadge.profile(profile))
                if (Usernames.isStored(profile.s("username"))) Text(ltr("@${profile.s("username")}"), fontSize = RafeeqType.caption, color = if (dark) pal.muted else pal.subtle, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                if (!official) Row(Modifier.clip(RoundedCornerShape(50)).background(pal.brand.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RankInsignia(tier.id, 20.dp)
                    Text(CommunityChrome.tr(tier.label) + " · " + ltr(CommunityProfile.formatPoints(profile["points"] ?: 0.0)), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brand, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
            // A 48dp target around a 13sp word (22 Dec): 4dp of padding left the whole control about 28dp tall.
            Text(CommunityChrome.tr("إغلاق"), Modifier.heightIn(min = eg.rafeeq.app.ui.fusion.FusionTokens.minTarget).clickable(onClick = onClose).padding(horizontal = 12.dp, vertical = 4.dp).wrapContentHeight(Alignment.CenterVertically), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brand, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.row)).background(if (dark) pal.night else pal.paper).padding(vertical = 8.dp)) {
            Stat(CommunityChrome.tr("مشاركات"), profile.n("postsCount").toInt(), pal.brand, Modifier.weight(1f))
            Stat(CommunityChrome.tr("تعليقات"), profile.n("commentsCount").toInt(), pal.brand, Modifier.weight(1f))
            Stat(CommunityChrome.tr("أفضل إجابة"), profile.n("bestAnswersCount").toInt(), pal.brass, Modifier.weight(1f))
        }
        @Suppress("UNCHECKED_CAST") val badgeIds = (profile["badges"] as? List<Any?>) ?: emptyList()
        val badges = badgeIds.mapNotNull { id -> CommunityData.BADGES[Js.str(id)] }
        if (badges.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            // FlowRow: badges wrap inside the sheet instead of scrolling off its edge.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                badges.forEach { b ->
                    Text(CommunityChrome.tr(b.label(health)), Modifier.clip(RoundedCornerShape(50)).background(if (dark) pal.brand.copy(alpha = 0.18f) else pal.paper).padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brand, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        @Suppress("UNCHECKED_CAST") val posts = (profile["posts"] as? List<JMap>) ?: emptyList()
        if (posts.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            MutedText(CommunityChrome.tr("آخر المشاركات:"), size = 12)
            Spacer(Modifier.height(8.dp))
            posts.forEach { up ->
                val title = up.s("title").ifEmpty { up.s("body").take(80) }.ifEmpty { CommunityChrome.tr("مشاركة") }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control)).background(if (dark) pal.night else pal.paper).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    Text(CommunityChrome.tr("{n} إعجاب", mapOf("n" to ltr("${up.n("likesCount").toInt()}"))) + " · " + CommunityChrome.tr("{n} تعليق", mapOf("n" to ltr("${up.n("commentsCount").toInt()}"))), fontSize = RafeeqType.caption, color = sub, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable private fun Stat(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        Text(label, fontSize = RafeeqType.caption, color = LocalRafeeq.current.subtle, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}
