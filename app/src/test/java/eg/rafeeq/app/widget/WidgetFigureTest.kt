package eg.rafeeq.app.widget

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The expenses card's figure (Ahmed's frame, 27 Dec 2026): «0.00» showed on the phone's ~350dp card while the
 * 164dp harness card showed «0», because the cents were dropped only when the card was narrow. The rule is the
 * amount, not the card.
 */
class WidgetFigureTest {
    @Test fun wholeAmountsLoseTheCents() {
        assertEquals("a zero is not a calculator", "0", WidgetFigure.money(0.0))
        assertEquals("a whole pound keeps its grouping", "1,250", WidgetFigure.money(1250.0))
        assertEquals("the budget line's shape", "25,000", WidgetFigure.money(25000.0))
        assertEquals("negative money keeps the sign", "-75", WidgetFigure.money(-75.0))
    }

    @Test fun piastresKeepTwoDecimals() {
        assertEquals("1,234.56", WidgetFigure.money(1234.56))
        assertEquals("0.50", WidgetFigure.money(0.5))
        assertEquals("a rounded-looking amount still shows its piastres", "0.10", WidgetFigure.money(0.1))
    }
}
