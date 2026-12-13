package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The line under the dhikr: legacy's `[ref, count>1 ? `${count} مرات` : ""].filter(Boolean).join(" · ")`
 * (studioCardImage.js devotional attribution, via familyCard.js:497). Latin digits, because the card is a picture
 * and legacy prints them that way.
 */
class DhikrCardLabelTest {
    @Test fun referenceAloneWhenReadOnce() = assertEquals("رواه مسلم", DhikrCardImage.attribution("رواه مسلم", 1))

    @Test fun referenceAndCountAboveOne() = assertEquals("رواه مسلم · 3 مرات", DhikrCardImage.attribution("رواه مسلم", 3))

    @Test fun noCountForZero() = assertEquals("رواه مسلم", DhikrCardImage.attribution("رواه مسلم", 0))

    @Test fun countAloneWhenThereIsNoReference() = assertEquals("7 مرات", DhikrCardImage.attribution("", 7))

    @Test fun nothingWhenNeitherIsKnown() = assertEquals("", DhikrCardImage.attribution("  ", 1))
}
