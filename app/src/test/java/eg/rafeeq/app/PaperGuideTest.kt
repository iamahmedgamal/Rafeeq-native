package eg.rafeeq.app

import eg.rafeeq.app.services.PaperFee
import eg.rafeeq.app.services.PaperGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The paper page's rules (19 Dec 2026): which service issues a paper, and which of the three answers the page may
 * give. The same cases run outside gradle in tools/paper-guide-check.sh, so the rules can be proven on a machine
 * with no Android SDK.
 */
class PaperGuideTest {
    @Test
    fun `a paper names the service that issues it`() {
        assertEquals("birth-cert", PaperGuide.issuerId("شهادة الميلاد (الرقم القومي المميكنة)", "passport"))
        assertEquals("id-card", PaperGuide.issuerId("بطاقة رقم قومي سارية وبياناتها محدّثة", "passport"))
        assertEquals("criminal-record", PaperGuide.issuerId("صحيفة الحالة الجنائية (فيش) حديثة", "passport"))
    }

    @Test
    fun `a service never issues the paper it asks for`() {
        assertNull(PaperGuide.issuerId("شهادة الميلاد المختومة", "birth-cert"))
        assertEquals("birth-cert", PaperGuide.issuerId("شهادة الميلاد المختومة", "id-card"))
    }

    @Test
    fun `a paper with no issuing record resolves to nothing`() {
        assertNull(PaperGuide.issuerId("3 صور ملونة 4×6 خلفية بيضاء حديثة", "passport"))
        assertNull(PaperGuide.issuerId("", "passport"))
    }

    @Test
    fun `the page answers all three questions from the issuing record`() {
        val issuer = PaperGuide.of(
            id = "birth-cert", name = "شهادة الميلاد المميكنة", office = "السجل المدني",
            online = "الطلب أونلاين على مصر الرقمية.", steps = listOf("جهّز النموذج", "قدّم الطلب"),
            fees = listOf(PaperFee("رسم الشهادة", "50 ج.م", "current")),
        )
        val facts = PaperGuide.facts(issuer)
        assertEquals("السجل المدني", facts.where)
        assertEquals(2, facts.steps.size)
        assertEquals(1, facts.fees.size)
        assertFalse(facts.gapWhere)
        assertFalse(facts.gapHow)
        assertFalse(facts.gapFee)
    }

    @Test
    fun `each question is admitted separately when the record does not answer it`() {
        val none = PaperGuide.facts(null)
        assertTrue(none.gapWhere && none.gapHow && none.gapFee)
        // An office and no published fee keeps the office: one gap never blanks the other two answers.
        val half = PaperGuide.facts(PaperGuide.of("x", "x", "السجل المدني", "", emptyList(), emptyList()))
        assertFalse(half.gapWhere)
        assertTrue(half.gapHow)
        assertTrue(half.gapFee)
    }

    @Test
    fun `the row route comes back as the three parts the screen needs`() {
        assertEquals(Triple("passport", "adult", 3), PaperGuide.parseRoute(PaperGuide.route("passport", "adult", 3)))
        assertEquals(Triple("passport", null, 0), PaperGuide.parseRoute(PaperGuide.route("passport", null, 0)))
        assertNull(PaperGuide.parseRoute("service:passport"))
        assertNull(PaperGuide.parseRoute("paper:passport|adult|x"))
        assertNull(PaperGuide.parseRoute(null))
    }
}
