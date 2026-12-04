package eg.rafeeq.app
import eg.rafeeq.app.ui.home.AskFabRule
import org.junit.Assert.*
import org.junit.Test
class AskFabRuleTest {
    @Test fun rule() {
        assertTrue(AskFabRule.hidden(0f, false)); assertTrue(AskFabRule.hidden(149.9f, false))
        assertFalse(AskFabRule.hidden(150f, false)); assertTrue(AskFabRule.hidden(400f, true)); assertFalse(AskFabRule.hidden(400f, false))
    }
}
