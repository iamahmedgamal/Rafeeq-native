package eg.rafeeq.app.i18n

import eg.rafeeq.app.community.CommunityData
import eg.rafeeq.app.community.RankVisuals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Hijri months and the rank list: both shared now, both checked against the dictionary/model that owns them. */
class HijriMonthsTest {

    @Test fun twelveHijriNamesMuharramFirst() {
        assertEquals(12, HijriMonths.ARABIC.size)
        assertEquals("محرم", HijriMonths.of(1))
        assertEquals("ذو الحجة", HijriMonths.of(12))
        assertNull(HijriMonths.of(13))
        assertNull(HijriMonths.of(0))
        assertEquals(12, HijriMonths.ARABIC.toSet().size)
    }

    @Test fun bothDictionariesTranslateEveryHijriMonth() {
        for (name in HijriMonths.ARABIC) {
            assertTrue("HomeProfileChrome has no English for $name", HomeProfileChrome.en.containsKey(name))
            assertTrue("WorshipChrome has no English for $name", WorshipChrome.en.containsKey(name))
        }
    }

    @Test fun theRanksComeFromTheListTheAppAwardsAgainst() {
        assertEquals(CommunityData.TIERS.size, RankVisuals.ALL.size)
        for (tier in CommunityData.TIERS) {
            val row = RankVisuals.ALL.firstOrNull { it.first == tier.id }
            assertTrue("no insignia row for ${tier.id}", row != null)
            assertEquals(tier.label, row!!.second)
            assertEquals(tier.min, row.third)
        }
        assertEquals("new", RankVisuals.key(null))
        assertEquals("new", RankVisuals.key("not-a-rank"))
    }
}
