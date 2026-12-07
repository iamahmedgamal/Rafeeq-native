package eg.rafeeq.app
import eg.rafeeq.app.fx.ExchangeDisplay
import org.junit.Assert.assertEquals
import org.junit.Test
class ExchangeDisplayTest {
    @Test fun matchesJsToFixed() {
        // Expected from node: [1.005,2.675,50.125,48.7549,0.5,49.995,47].map(x=>x.toFixed(2))
        assertEquals("1.00|2.67|50.13|48.75|0.50|49.99|47.00", listOf(1.005, 2.675, 50.125, 48.7549, 0.5, 49.995, 47.0).joinToString("|") { ExchangeDisplay.rateLabel(it) })
        // A missing rate is an empty label, never a dash: the caller drops the element instead.
        assertEquals("||", listOf(null, 0.0, -1.0).joinToString("|") { ExchangeDisplay.rateLabel(it) })
    }
}
