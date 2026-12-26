package eg.rafeeq.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * إثبات P0 للمنبهات (خطة الإثبات، ٢١ ديسمبر): قرار واحد لكل المنبهات، والمنبه بيتعمل في كل الحالات.
 */
class AlarmPlanTest {

    private class RecordingSink(private val exactThrows: Boolean = false) : AlarmSink {
        var exactCalls = 0
        var inexactCalls = 0
        override fun exact(atMillis: Long) {
            exactCalls++
            if (exactThrows) throw SecurityException("grant withdrawn")
        }
        override fun inexact(atMillis: Long) {
            inexactCalls++
        }
    }

    @Test
    fun inexactWhenThePermissionIsMissing() {
        val sink = RecordingSink()
        assertFalse(AlarmPlan.set(sink, granted = false, atMillis = 1_000L))
        assertEquals(0, sink.exactCalls)
        assertEquals("المنبه لازم يتعمل حتى من غير الإذن", 1, sink.inexactCalls)
    }

    @Test
    fun fallsBackToInexactWhenExactThrows() {
        val sink = RecordingSink(exactThrows = true)
        assertFalse(AlarmPlan.set(sink, granted = true, atMillis = 1_000L))
        assertEquals(1, sink.exactCalls)
        assertEquals("لو الدقيق رمى، غير الدقيق لازم يتعمل", 1, sink.inexactCalls)
    }

    @Test
    fun exactWhenThePermissionIsGranted() {
        val sink = RecordingSink()
        assertTrue(AlarmPlan.set(sink, granted = true, atMillis = 1_000L))
        assertEquals(1, sink.exactCalls)
        assertEquals(0, sink.inexactCalls)
    }

    @Test
    fun inexactSuccessIsNotFailure() {
        assertEquals(AlarmPlan.Outcome.INEXACT,
            AlarmPlan.setResult(RecordingSink(), granted = false, atMillis = 1_000L))
    }

    @Test
    fun aRejectedFallbackIsNotReportedAsScheduled() {
        var exactAttempts = 0
        var inexactAttempts = 0
        val sink = object : AlarmSink {
            override fun exact(atMillis: Long) { exactAttempts++; throw SecurityException("grant withdrawn") }
            override fun inexact(atMillis: Long) { inexactAttempts++; throw IllegalStateException("unavailable") }
        }
        assertEquals(AlarmPlan.Outcome.FAILED, AlarmPlan.setResult(sink, granted = true, atMillis = 1_000L))
        assertEquals(1, exactAttempts)
        assertEquals(1, inexactAttempts)
    }

    @Test
    fun onlyOnePlaceSetsAlarms() {
        val root = sourceRoot()
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .filter { f -> f.readLines().any { it.isCall() } }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .sorted()
            .toList()
        assertEquals(
            "كل منبه لازم يمر على AlarmPlan — الملفات دي بتجدول بإيدها",
            listOf("eg/rafeeq/app/core/ExactAlarms.kt"),
            offenders,
        )
    }

    /**
     * النداء نفسه مش ذكره في تعليق: `AdhanScheduler` و`MushafAutomations` بيشرحوا في تعليقاتهم إنهم
     * بيمروا على AlarmPlan وبيذكروا اسم الدالة القديمة — السكان بيدوّر على نداء، مش على كلمة.
     */
    private fun String.isCall(): Boolean {
        val line = trim()
        if (line.startsWith("//") || line.startsWith("*") || line.startsWith("/*")) return false
        return line.contains("setExactAndAllowWhileIdle(") || line.contains("setAndAllowWhileIdle(")
    }

    /** وحدة الاختبار بتشتغل من مجلد الموديول (app/)، أو من جذر المشروع. */
    private fun sourceRoot(): File {
        val candidates = listOf(File("src/main/java"), File("app/src/main/java"))
        return candidates.firstOrNull { it.isDirectory }
            ?: error("مش لاقي src/main/java من ${File(".").absolutePath}")
    }
}
