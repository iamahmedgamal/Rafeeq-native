package eg.rafeeq.app.community

import eg.rafeeq.app.community.ui.CommunityGuestFeedLogic
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityGuestFeedTest {
    @Test fun parsesThePublicFeedAndSkipsEmptyRows() {
        val json = JSONObject().put("ok", true).put("posts", JSONArray()
            .put(JSONObject().put("id", "p1").put("room", "transit").put("title", "مترو العتبة").put("body", "زحمة؟").put("authorName", "منى").put("commentsCount", 4))
            .put(JSONObject().put("id", "p2").put("title", "").put("body", ""))
            .put(JSONObject().put("title", "no id")))
        val posts = CommunityGuestFeedLogic.parse(json)
        assertEquals(1, posts.size)
        assertEquals("منى", posts.single().author)
        assertEquals(4, posts.single().comments)
    }

    @Test fun aFailedOrMissingAnswerIsAnEmptyFeed() {
        assertTrue(CommunityGuestFeedLogic.parse(null).isEmpty())
        assertTrue(CommunityGuestFeedLogic.parse(JSONObject().put("ok", false)).isEmpty())
    }
}
