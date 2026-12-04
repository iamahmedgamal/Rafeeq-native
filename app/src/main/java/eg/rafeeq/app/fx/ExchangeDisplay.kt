package eg.rafeeq.app.fx
import java.math.BigDecimal
import java.math.RoundingMode
/** utils/exchangeDisplay.js exchangeRateLabel. BigDecimal(double) is exact, so rounding matches JS toFixed(2). */
object ExchangeDisplay {
    fun rateLabel(rate: Double?): String = if (rate != null && rate.isFinite() && rate > 0) BigDecimal(rate).setScale(2, RoundingMode.HALF_UP).toPlainString() else "—"
}
