package eg.rafeeq.app.bills

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * A transparent estimate, not an official tariff engine. Rafeeq never supplies an assumed tariff:
 * the user enters the unit price and any fixed charges printed on their bill.
 */
object InvoiceEstimate {
    enum class Utility(val label: String, val unit: String, val readingBased: Boolean) {
        ELECTRICITY("كهربا", "كيلوواط ساعة", true),
        WATER("مياه", "متر مكعب", true),
        GAS("غاز", "وحدة استهلاك", true),
        INTERNET("إنترنت", "شهر", false),
        MOBILE("موبايل", "شهر", false)
    }

    data class Input(
        val utility: Utility,
        val previousReading: Double = 0.0,
        val currentReading: Double = 0.0,
        val unitPrice: Double,
        val fixedCharges: Double = 0.0,
        val otherCharges: Double = 0.0,
        val discount: Double = 0.0
    )

    data class Result(
        val usage: Double,
        val consumption: Double,
        val fixedCharges: Double,
        val otherCharges: Double,
        val discount: Double,
        val total: Double
    )

    sealed class Outcome {
        data class Valid(val result: Result) : Outcome()
        data class Invalid(val reason: String) : Outcome()
    }

    fun calculate(input: Input): Outcome {
        val values = listOf(input.previousReading, input.currentReading, input.unitPrice,
            input.fixedCharges, input.otherCharges, input.discount)
        if (values.any { !it.isFinite() }) return Outcome.Invalid("راجع الأرقام اللي كتبتها")
        if (input.unitPrice < 0 || input.fixedCharges < 0 || input.otherCharges < 0 || input.discount < 0) {
            return Outcome.Invalid("الأسعار والرسوم والخصم لازم تكون صفر أو أكتر")
        }
        if (input.utility.readingBased && (input.previousReading < 0 || input.currentReading < 0)) {
            return Outcome.Invalid("قراءات العداد ما ينفعش تكون بالسالب")
        }
        if (input.utility.readingBased && input.currentReading < input.previousReading) {
            return Outcome.Invalid("القراءة الحالية أقل من القراءة السابقة")
        }
        val usage = if (input.utility.readingBased) input.currentReading - input.previousReading else 1.0
        val consumption = money(usage * input.unitPrice)
        val subtotal = consumption + input.fixedCharges + input.otherCharges - input.discount
        if (subtotal < 0) return Outcome.Invalid("الخصم أكبر من قيمة الاستهلاك والرسوم")
        return Outcome.Valid(Result(
            usage = money(usage), consumption = consumption,
            fixedCharges = money(input.fixedCharges), otherCharges = money(input.otherCharges),
            discount = money(input.discount), total = money(subtotal)
        ))
    }

    private fun money(value: Double): Double = BigDecimal.valueOf(value)
        .setScale(2, RoundingMode.HALF_UP).toDouble()
}
