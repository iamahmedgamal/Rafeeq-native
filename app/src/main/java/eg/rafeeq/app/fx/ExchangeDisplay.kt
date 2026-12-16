package eg.rafeeq.app.fx
import java.math.BigDecimal
import java.math.RoundingMode
/** utils/exchangeDisplay.js exchangeRateLabel. BigDecimal(double) is exact, so rounding matches JS toFixed(2). */
object ExchangeDisplay {
    /** The rate as text, or an empty string when there is no usable rate. Callers omit the element rather than draw a placeholder. */
    fun rateLabel(rate: Double?): String = if (rate != null && rate.isFinite() && rate > 0) BigDecimal(rate).setScale(2, RoundingMode.HALF_UP).toPlainString() else ""

    /**
     * The rate the row prints is the rate the calculator multiplies (web
     * exchangeDisplay.js, Ahmed 8 Dec): the stored rate carries four decimals
     * and the row prints two, so multiplying the stored one disagreed with
     * the row beside it. Rounded once, both use the same value.
     */
    fun rateValue(rate: Double?): Double? =
        if (rate != null && rate.isFinite() && rate > 0) BigDecimal(rate).setScale(2, RoundingMode.HALF_UP).toDouble() else null
}
