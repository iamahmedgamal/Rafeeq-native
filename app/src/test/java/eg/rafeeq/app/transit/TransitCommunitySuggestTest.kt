package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suggest-a-line rules (Ahmed, 2026-12-11): new suggestions are road types
 * only — microbus, public bus/minibus, SuperJet/intercity. Fixed networks
 * (metro, train, BRT, LRT, monorail) are never suggestable, but stored
 * legacy suggestions of those types still display with their honest label.
 * The suggester name shows only when a real name field exists; a uid is
 * never presented as a name.
 */
class TransitCommunitySuggestTest {

    @Test
    fun suggestableModesAreRoadTypesOnly() {
        assertEquals(
            listOf("microbus", "bus", "intercity"),
            TransitCommunity.SUGGESTABLE_MODES.map { it.id },
        )
        assertTrue(TransitCommunity.isSuggestable("microbus"))
        assertTrue(TransitCommunity.isSuggestable("bus"))
        assertTrue(TransitCommunity.isSuggestable("intercity"))
        for (fixed in listOf("metro", "train", "brt", "lrt", "monorail", null, "", "unknown")) {
            assertFalse("mode $fixed must not be suggestable", TransitCommunity.isSuggestable(fixed))
        }
    }

    @Test
    fun draftNeverWritesAFixedNetworkMode() {
        for (fixed in listOf("metro", "train", "brt", "lrt", "monorail")) {
            val draft = TransitCommunity.draft(
                fixed, "", "", "", "رمسيس", "المنيب", "", "", "", "", "",
            )
            assertEquals("microbus", draft["mode"])
        }
        val ok = TransitCommunity.draft(
            "intercity", "", "", "", "القاهرة", "الإسكندرية", "", "", "", "", "",
        )
        assertEquals("intercity", ok["mode"])
    }

    @Test
    fun storedLegacyModesKeepTheirHonestLabel() {
        assertEquals("مترو الأنفاق", TransitCommunity.modeLabelAr("metro"))
        assertEquals("قطارات", TransitCommunity.modeLabelAr("train"))
        assertEquals("ميكروباص", TransitCommunity.modeLabelAr("microbus"))
        assertEquals("مواصلة", TransitCommunity.modeLabelAr("something-else"))
        assertEquals("مواصلة", TransitCommunity.modeLabelAr(null))
    }

    @Test
    fun suggesterNameOnlyFromNameFields() {
        assertEquals(
            "أحمد",
            TransitCommunity.suggesterName(linkedMapOf<String, Any?>("createdByName" to "أحمد")),
        )
        assertEquals(
            "سارة",
            TransitCommunity.suggesterName(linkedMapOf<String, Any?>("authorName" to " سارة ")),
        )
        // A uid alone is never shown as a name.
        assertEquals(
            "",
            TransitCommunity.suggesterName(linkedMapOf<String, Any?>("createdBy" to "uid-123")),
        )
        assertEquals("", TransitCommunity.suggesterName(linkedMapOf<String, Any?>()))
    }

    @Test
    fun pointsNoteMatchesTheServerAward() {
        assertEquals(10, TransitCommunity.POINTS_ON_APPROVAL)
        assertTrue(TransitCommunity.POINTS_NOTE.contains("10"))
    }
}
