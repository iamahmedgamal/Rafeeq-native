package eg.rafeeq.app

import eg.rafeeq.app.inbox.InboxHint
import eg.rafeeq.app.inbox.InboxMsg
import org.junit.Assert.assertEquals
import org.junit.Test

/** The hint follows what a row opens, never the row's shape. */
class InboxHintTest {

    private fun msg(postId: String = "", targetTab: String = "", from: String = "") =
        InboxMsg("id", "title", "body", 1_764_600_000L, from = from, targetTab = targetTab, postId = postId)

    @Test fun aPostRowOffersThePost() {
        assertEquals("اضغط لفتح المشاركة ←", InboxHint.forMsg(msg(postId = "p1")))
    }

    @Test fun aTabRowOffersTheSectionNotThePost() {
        val hint = InboxHint.forMsg(msg(targetTab = "worship"))
        assertEquals("اضغط لفتح القسم ←", hint)
        assert(!hint.contains("المشاركة"))
    }

    @Test fun aCommunityRowWithNoPostOffersTheCommunity() {
        assertEquals("اضغط لفتح المجتمع ←", InboxHint.forMsg(msg(from = "community")))
    }

    @Test fun aRowThatOpensNothingOffersNothing() {
        assertEquals("", InboxHint.forMsg(msg()))
    }

    @Test fun aPostWinsOverATabBecauseThatIsWhatTheRowOpensFirst() {
        assertEquals("اضغط لفتح المشاركة ←", InboxHint.forMsg(msg(postId = "p1", targetTab = "worship")))
    }
}
