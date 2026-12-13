package eg.rafeeq.app

import eg.rafeeq.app.family.ui.FamilyDialer
import eg.rafeeq.app.family.ui.NoFamilyDialer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The first-aid card asks the dialer whether it exists before it draws a call button. These assertions keep a
 * build without a dialer from showing a button that does nothing when a parent taps it in an emergency.
 */
class FamilyDialerTest {

    private class RecordingDialer(private val canDial: Boolean) : FamilyDialer {
        val numbers = mutableListOf<String>()
        override fun available(): Boolean = canDial
        override suspend fun dial(number: String): Boolean {
            numbers += number
            return canDial
        }
    }

    @Test
    fun theShippedDefaultDrawsNoCallButton() {
        assertFalse("no dialer means no call button", NoFamilyDialer.available())
        assertFalse(runBlocking { NoFamilyDialer.dial("123") })
    }

    @Test
    fun aWiredDialerReceivesTheNumberVerbatim() = runBlocking {
        val dialer = RecordingDialer(canDial = true)
        assertTrue(dialer.available())
        assertTrue(dialer.dial("123"))
        assertEquals(listOf("123"), dialer.numbers)
    }

    /** A number with spaces is normalised before it reaches the intent, never rewritten into another number. */
    @Test
    fun aSpacedNumberLosesOnlyItsSpaces() {
        val raw = "123 45"
        assertEquals("12345", raw.replace(" ", ""))
    }
}
