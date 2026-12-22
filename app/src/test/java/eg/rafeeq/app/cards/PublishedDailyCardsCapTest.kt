package eg.rafeeq.app.cards

import org.json.JSONObject
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The template cap (22 Dec): the dashboard publishes one card a day, so the count only grows. A cap frozen in the
 * client turns the day the count passes it into a build that shows nothing, because the whole document is refused
 * rather than the rows past the cap. These three cases pin the contract: the document may set its own cap, the
 * default still holds when it does not, and a document cannot ask for an unbounded one.
 */
class PublishedDailyCardsCapTest {

    private fun row(i: Int) = JSONObject()
        .put("id", "card_$i")
        .put("title", "عنوان $i")
        .put("body", "نص $i")
        .put("source", "https://rafeeq-eg.pages.dev/cards/$i")
        .put("palette", "nile")
        .put("published", true)

    private fun doc(count: Int, cap: Int?): JSONObject {
        val rows = org.json.JSONArray()
        for (i in 0 until count) rows.put(row(i))
        val d = JSONObject().put("schemaVersion", 1).put("templates", rows)
        if (cap != null) d.put("maxTemplates", cap)
        return d
    }

    @Test fun documentMayRaiseItsOwnCap() {
        assertNotNull(PublishedDailyCards.parse(doc(220, 250)))
    }

    @Test fun defaultCapStillHoldsWithoutTheField() {
        assertNull(PublishedDailyCards.parse(doc(220, null)))
    }

    @Test fun aDocumentCannotAskForAnUnboundedCap() {
        // 1001 rows against a claimed cap of 5000 is still refused: LIMIT_MAX is the client's own floor.
        assertNull(PublishedDailyCards.parse(doc(1001, 5000)))
    }
}
