package eg.rafeeq.app.suggestions

import org.junit.Assert.*
import org.junit.Test

class ManualSuggestionIntakeTest {
    @Test fun genericCorrectionNamesCorrectSubjectWithoutInventingRecordId() {
        val target = SuggestionQueue.manualTarget("service", "  بطاقة   الرقم القومي ")
        assertEquals("service", target.kind)
        assertEquals("بطاقة الرقم القومي", target.label)
        assertTrue(target.id.startsWith("manual_"))
        assertEquals(target, SuggestionQueue.manualTarget("service", "بطاقة الرقم القومي"))
        assertNotEquals(target.id, SuggestionQueue.manualTarget("route", "بطاقة الرقم القومي").id)
        assertNull(SuggestionQueue.problem(SuggestionQueue.Draft("error", "الأوراق اتغيرت في المكتب", target)))
        assertNotNull(SuggestionQueue.problem(SuggestionQueue.Draft("edit", "تعديل رسوم الخدمة", SuggestionQueue.manualTarget("service", ""))))
        assertEquals("", SuggestionQueue.manualTarget("service", "x").id)
    }
    @Test fun contextualServiceRetainsCanonicalIdAndEvidenceIsReviewText() {
        val target = SuggestionQueue.Target("service", "national-id", "بطاقة · بدل فاقد")
        val text = SuggestionQueue.correctionText("الرسوم اتغيرت", "موقع الجهة يوم 26/12")
        val draft = SuggestionQueue.draft("edit", text, target)
        assertEquals(target, draft.target)
        assertNull(draft.payload)
        assertTrue(draft.text.contains("مصدر أو تفاصيل التحقق"))
        assertTrue(draft.text.contains("موقع الجهة يوم 26/12"))
        assertNull(SuggestionQueue.problem(draft))
        assertEquals("تعديل واضح", SuggestionQueue.correctionText("تعديل واضح", ""))
        assertNotNull(SuggestionQueue.problem(SuggestionQueue.Draft("error", SuggestionQueue.correctionText("x".repeat(990), "y".repeat(50)), target)))
    }
}
