package eg.rafeeq.app.community.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import eg.rafeeq.app.community.CommunityData
import eg.rafeeq.app.core.Http
import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.onCardText
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/** One post as a guest sees it: the public face only, from /api/community?action=public_feed. */
data class GuestPost(val id: String, val room: String, val title: String, val body: String, val author: String, val official: Boolean, val comments: Int)

object CommunityGuestFeedLogic {
    const val PATH = "/api/community?action=public_feed"

    /** Pure, so it is tested: a malformed row is skipped, never drawn as an empty card. */
    fun parse(json: JSONObject?): List<GuestPost> {
        val rows = json?.takeIf { it.optBoolean("ok") }?.optJSONArray("posts") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { i ->
            val o = rows.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id"); val title = o.optString("title").trim(); val body = o.optString("body").trim()
            if (id.isBlank() || (title.isBlank() && body.isBlank())) return@mapNotNull null
            GuestPost(id, o.optString("room"), title, body, o.optString("authorName"),
                o.optBoolean("official"), o.optInt("commentsCount"))
        }
    }
}

/**
 * The community a guest can look at (Ahmed, 29 Dec 2026): the newest posts, read-only, under the sign-in card.
 * Tapping a post asks for the sign-in, since reading the answers and replying are what an account is for. Nothing
 * here touches Firestore; the server answers from a cached copy, so a guest's scroll costs no daily reads.
 * Offline or empty, the section is simply not drawn and the sign-in card stands alone, as before.
 */
@Composable
fun CommunityGuestFeed(http: Http, onSignIn: () -> Unit) {
    var posts by remember { mutableStateOf<List<GuestPost>>(emptyList()) }
    LaunchedEffect(Unit) {
        posts = try { CommunityGuestFeedLogic.parse(http.getJson(CommunityGuestFeedLogic.PATH)) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }
    if (posts.isEmpty()) return
    val p = LocalRafeeq.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        SectionTitle(CommunityChrome.tr("أحدث أسئلة وتجارب الناس"))
        for (post in posts) {
            RfCard(onClick = onSignIn) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MutedText(CommunityChrome.tr(CommunityData.ROOMS.firstOrNull { it.id == post.room }?.label ?: "خلّص ورقك"))
                    MutedText(if (post.official) CommunityChrome.tr("رفيق") else post.author)
                }
                if (post.title.isNotBlank()) Text(post.title, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                    fontWeight = FontWeight.Bold, color = p.onCardText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (post.body.isNotBlank()) Text(post.body, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    color = p.onCardText, maxLines = 3, overflow = TextOverflow.Ellipsis)
                MutedText(if (post.comments > 0) CommunityChrome.tr("{n} رد · سجّل عشان تقرا وترد", mapOf("n" to post.comments.toString()))
                    else CommunityChrome.tr("لسه مفيش ردود · سجّل وكن أول واحد يرد"))
            }
        }
    }
}
