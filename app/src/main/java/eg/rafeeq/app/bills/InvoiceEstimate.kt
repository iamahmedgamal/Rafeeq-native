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
        // The total is the sum of the rounded lines the person actually reads:
        // rounding only at the end printed lines that did not add up to the total.
        val fixed = money(input.fixedCharges)
        val other = money(input.otherCharges)
        val discount = money(input.discount)
        val total = money(consumption + fixed + other - discount)
        if (total < 0) return Outcome.Invalid("الخصم أكبر من قيمة الاستهلاك والرسوم")
        return Outcome.Valid(Result(
            usage = money(usage), consumption = consumption,
            fixedCharges = fixed, otherCharges = other,
            discount = discount, total = total
        ))
    }

    private fun money(value: Double): Double = BigDecimal.valueOf(value)
        .setScale(2, RoundingMode.HALF_UP).toDouble()
}
