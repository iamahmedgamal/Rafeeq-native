package eg.rafeeq.app.fx
import java.math.BigDecimal
import java.math.RoundingMode
/** utils/exchangeDisplay.js exchangeRateLabel. BigDecimal(double) is exact, so rounding matches JS toFixed(2). */
object ExchangeDisplay {
    /** The rate as text, or an empty string when there is no usable rate. Callers omit the element rather than draw a placeholder. */
    fun rateLabel(rate: Double?): String = if (rate != null && rate.isFinite() && rate > 0) BigDecimal(rate).setScale(2, RoundingMode.HALF_UP).toPlainString() else ""
}
