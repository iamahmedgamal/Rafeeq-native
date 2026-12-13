package eg.rafeeq.app.inbox

import eg.rafeeq.app.ui.home.AskFabScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRoutingTest {

    private fun msg(targetTab: String = "", postId: String = "", commentId: String = "", from: String = "") =
        InboxMsg(id = "1", title = "t", body = "b", tsSeconds = 0L, from = from, targetTab = targetTab, postId = postId, commentId = commentId)

    @Test fun postIdWithoutTargetTabOpensCommunityPost() {
        val d = NotificationRouting.destination(msg(postId = "p9"))
        assertEquals(NotificationRouting.Destination.Post("community", "p9", null), d)
    }

    @Test fun explicitTargetTabWins() {
        val d = NotificationRouting.destination(msg(targetTab = "community", postId = "p9", commentId = "c2"))
        assertEquals(NotificationRouting.Destination.Post("community", "p9", "c2"), d)
    }

    @Test fun communityOriginWithoutPostOpensTab() {
        assertEquals(NotificationRouting.Destination.Tab("community"),
            NotificationRouting.destination(msg(from = "community_reply")))
    }

    @Test fun tabOnlyAndEmpty() {
        assertEquals(NotificationRouting.Destination.Tab("transit"),
            NotificationRouting.destination(msg(targetTab = "transit")))
        assertEquals(NotificationRouting.Destination.None, NotificationRouting.destination(msg()))
    }

    @Test fun normalisedFillsTabOnlyWhenBlank() {
        assertEquals("community", NotificationRouting.normalised(msg(postId = "p1")).targetTab)
        assertEquals("transit", NotificationRouting.normalised(msg(targetTab = "transit", postId = "p1")).targetTab)
    }

    @Test fun fabEverywhereExceptWorship() {
        assertTrue(AskFabScope.showsOn("home"))
        assertTrue(AskFabScope.showsOn("transit"))
        assertTrue(AskFabScope.showsOn("community"))
        assertTrue(AskFabScope.showsOn(null))
        assertFalse(AskFabScope.showsOn("worship"))
        assertFalse(AskFabScope.showsOn("mushaf:12"))
        assertFalse(AskFabScope.showsOn("prayer-times"))
        assertFalse(AskFabScope.showsOn("compass"))
    }
}
