package eg.rafeeq.app

import eg.rafeeq.app.assistant.AssistantData
import eg.rafeeq.app.assistant.AssistantGuidance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The saved-answer fallback must not answer a neighbouring question. «الجيزة» is a metro station and also half of
 * «القاهرة والجيزة», so a question about government paperwork used to come back as a transit card; a wrong answer
 * delivered confidently costs more than no answer, so the guard says it does not know instead. The transit and school
 * questions that legitimately hit those matchers keep their answers, and the legacy corpus test (AssistantGuidanceTest,
 * 31 cases generated from the JS) is the proof that nothing else moved.
 */
class AssistantFallbackGuardTest {

    private val data = AssistantData(
        emergency = listOf("الإسعاف" to "123"),
        services = emptyList(),
        metroNames = listOf("الجيزة", "المعادي", "الشهداء"),
        busRoutes = listOf("1000"),
        schoolNames = listOf("مدرسة الجيزة الابتدائية"),
    )

    private fun answer(q: String) = AssistantGuidance.localSmartAnswer(q, data, true)

    @Test fun aStationNameInsideANonTransitQuestionIsNotAnAnswer() {
        val q = "اعمل خطة أسبوع كاملة لإنهاء 6 مصالح حكومية في القاهرة والجيزة، رتبها بالأولوية، واحسب الرسوم الكلية"
        assertEquals(AssistantGuidance.NO_SAVED, answer(q))
    }

    @Test fun aRealRouteQuestionStillAnswers() {
        assertTrue(answer("مترو من الجيزة للمعادي").contains("المواصلات"))
        assertTrue(answer("القاهرة ← قنا").contains("المواصلات"))
        assertTrue(answer("من الجيزة للمعادي").contains("المواصلات"))
    }

    @Test fun aSchoolQuestionGetsTheSchoolLineNotTheStationCard() {
        val a = answer("مدارس الجيزة")
        assertTrue("school line expected, got: $a", a.contains("المدارس"))
        assertFalse("a station card must not answer a schools question", a.contains("دليل المترو"))
    }

    @Test fun aQuestionWithNoSavedAnswerSaysSoInsteadOfGuessing() {
        assertEquals(AssistantGuidance.NO_SAVED, answer("إزاي أغير إطار العربية؟"))
    }
}
