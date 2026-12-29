package eg.rafeeq.app.assistant

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ReminderDraftTest {
    private val today = LocalDate.of(2026, 12, 29)

    @Test fun parsesEgyptianAndEnglishReminderPrompts() {
        val r1 = ReminderDraft.parse("فكرني أجدد الباسبور الشهر الجاي", today)!!
        assertEquals("أجدد الباسبور", r1.title)
        assertEquals(today.plusMonths(1), r1.dueDate)
        assertEquals("المستندات", r1.category)

        val r2 = ReminderDraft.parse("ذكرني أدفع فاتورة النت بعد 5 أيام", today)!!
        assertEquals("أدفع فاتورة النت", r2.title)
        assertEquals(today.plusDays(5), r2.dueDate)

        val r3 = ReminderDraft.parse("remind me to call doctor tomorrow", today)!!
        assertEquals("call doctor", r3.title)
        assertEquals(today.plusDays(1), r3.dueDate)
        assertEquals("الصحة", r3.category)
    }

    @Test fun ignoresNormalQuestions() {
        assertNull(ReminderDraft.parse("ازاي اطلع باسبور", today))
        assertNull(ReminderDraft.parse("فكرني ", today))
    }
}
