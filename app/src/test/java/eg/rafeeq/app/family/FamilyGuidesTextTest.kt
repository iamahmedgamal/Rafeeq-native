package eg.rafeeq.app.family

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Family.jsx:716. The unverified-edit line is a claim about verification, so its wording is fixed, the date is
 * isolated so RTL cannot reorder it, and the link covers exactly the words "مصدر التعديل" and nothing else.
 */
class FamilyGuidesTextTest {

    private val date = "2026-03-09"

    @Test fun lineReadsAsLegacyWritesIt() {
        val expected = FamilyText.QA_EDITED + " · " + FamilyGuidesEdit.dmy(date) + " · " +
            FamilyText.QA_EDIT_SOURCE + ". " + FamilyText.QA_EDIT_SCOPE
        assertEquals(expected, FamilyText.qaEditLine(date).replace("\u2066", "").replace("\u2069", ""))
    }

    @Test fun dateIsIsolated() {
        val line = FamilyText.qaEditLine(date)
        assertTrue(line.contains("\u2066" + FamilyGuidesEdit.dmy(date) + "\u2069"))
    }

    @Test fun anchorCoversExactlyTheSourceWords() {
        val line = FamilyText.qaEditLine(date)
        val anchor = FamilyText.qaEditAnchor(date)
        assertEquals(FamilyText.QA_EDIT_SOURCE, line.substring(anchor.first, anchor.last + 1))
    }

    @Test fun anchorDoesNotSwallowTheRestOfTheSentence() {
        val line = FamilyText.qaEditLine(date)
        val anchor = FamilyText.qaEditAnchor(date)
        assertFalse(line.substring(anchor.first, anchor.last + 1).contains(FamilyText.QA_EDIT_SCOPE))
        assertTrue(line.substring(anchor.last + 1).startsWith("."))
    }

    @Test fun onlyHttpsIsOfferedAsALink() {
        fun guide(url: String) = QaGuide(
            id = "g1", age = "0-3", q = "q", a = "a", source = "s",
            edit = GuideEdit("unconfirmed", date, url)
        )
        assertEquals("https://example.org/x", FamilyGuidesEdit.sourceUrl(guide("https://example.org/x")))
        assertEquals(null, FamilyGuidesEdit.sourceUrl(guide("http://example.org/x")))
        assertEquals(null, FamilyGuidesEdit.sourceUrl(guide("javascript:alert(1)")))
        assertTrue(FamilyGuidesEdit.isUnconfirmed(guide("https://example.org/x")))
    }
}
