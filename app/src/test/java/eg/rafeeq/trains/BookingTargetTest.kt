package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * إثبات P0 للينك الحجز (خطة الإثبات، ٢١ ديسمبر): مصدر واحد، والصفحة العربية.
 * كان `/en/` في المحرك و`/ar/` في شاشة القطارات، فنفس الرحلة بتفتح صفحتين مختلفتين.
 */
class BookingTargetTest {

    @Test
    fun bookingPageIsArabic() {
        assertTrue(
            "صفحة الحجز لازم تكون العربية: ${EnrEndpoints.BOOKING_PAGE}",
            EnrEndpoints.BOOKING_PAGE.endsWith("/ar/booktickets"),
        )
    }

    @Test
    fun oneBookingConstantInSources() {
        // الفرع الضيق مفيهوش شاشة القطارات، فالمصدر الواحد هو EnrEndpoints.BOOKING_PAGE، وأي ملف تاني
        // بيكتب اللينك بإيده بيتلقط هنا.
        val root = sourceRoot()
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .filter { it.readText().contains("railway/ar/booktickets") }
            .map { it.relativeTo(root).path }
            .sorted()
            .toList()
        assertEquals("لينك الحجز مكتوب في مكان واحد بس", listOf("eg/rafeeq/trains/EnrApi.kt"), offenders)
    }

    @Test
    fun noEnglishBookingPageInSources() {
        val root = sourceRoot()
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .filter { it.readText().contains("/en/booktickets") }
            .map { it.relativeTo(root).path }
            .sorted()
            .toList()
        assertEquals("مفيش صفحة حجز إنجليزي في السورس", emptyList<String>(), offenders)
        assertFalse(EnrEndpoints.BOOKING_PAGE.contains("/en/"))
    }

    private fun sourceRoot(): File {
        val candidates = listOf(File("src/main/java"), File("app/src/main/java"))
        return candidates.firstOrNull { it.isDirectory }
            ?: error("مش لاقي src/main/java من ${File(".").absolutePath}")
    }
}
