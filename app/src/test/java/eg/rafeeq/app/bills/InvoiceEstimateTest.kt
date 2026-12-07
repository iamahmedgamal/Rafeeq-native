package eg.rafeeq.app.bills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceEstimateTest {
    // The exact reasons InvoiceEstimate returns. Asserting the message, not just "something was rejected",
    // because a different guard rejecting the same input would otherwise pass the test that names this rule.
    private val reasonNegativeInputs = "الأسعار والرسوم والخصم لازم تكون صفر أو أكتر"
    private val reasonNegativeReading = "قراءات العداد ما ينفعش تكون بالسالب"
    private val reasonReversedReadings = "القراءة الحالية أقل من القراءة السابقة"
    private val reasonDiscountTooBig = "الخصم أكبر من قيمة الاستهلاك والرسوم"
    private val reasonNotNumbers = "راجع الأرقام اللي كتبتها"

    private fun reason(out: InvoiceEstimate.Outcome): String {
        assertTrue("expected Invalid, got $out", out is InvoiceEstimate.Outcome.Invalid)
        return (out as InvoiceEstimate.Outcome.Invalid).reason
    }

    @Test fun meterUsageAndTotalAreCalculatedFromUserTariff() {
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.ELECTRICITY, previousReading = 120.0, currentReading = 170.0,
            unitPrice = 1.75, fixedCharges = 8.0, otherCharges = 2.5, discount = 1.0
        )) as InvoiceEstimate.Outcome.Valid
        assertEquals(50.0, out.result.usage, 0.0)
        assertEquals(87.5, out.result.consumption, 0.0)
        assertEquals(97.0, out.result.total, 0.0)
    }

    @Test fun monthlyPackageUsesOneUnit() {
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.INTERNET, unitPrice = 300.0, fixedCharges = 5.0
        )) as InvoiceEstimate.Outcome.Valid
        assertEquals(305.0, out.result.total, 0.0)
    }

    @Test fun reversedMeterReadingsAreRejectedByTheReadingRule() {
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.WATER, previousReading = 80.0, currentReading = 70.0, unitPrice = 2.0
        ))
        assertEquals(reasonReversedReadings, reason(out))
    }

    @Test fun discountCannotMakeBillNegative() {
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.MOBILE, unitPrice = 50.0, discount = 60.0
        ))
        assertEquals(reasonDiscountTooBig, reason(out))
    }

    @Test fun negativeReadingIsRejectedByTheReadingRule() {
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.GAS, previousReading = -5.0, currentReading = 10.0, unitPrice = 3.0
        ))
        assertEquals(reasonNegativeReading, reason(out))
    }

    @Test fun negativeTariffIsRejectedByTheNegativeRule() {
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.MOBILE, unitPrice = -1.0
        ))
        assertEquals(reasonNegativeInputs, reason(out))
    }

    @Test fun nonFiniteValuesAreRejectedBeforeAnyArithmetic() {
        val notANumber = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.MOBILE, unitPrice = Double.NaN
        ))
        assertEquals(reasonNotNumbers, reason(notANumber))
        val infinite = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.ELECTRICITY, previousReading = 0.0,
            currentReading = Double.POSITIVE_INFINITY, unitPrice = 1.0
        ))
        assertEquals(reasonNotNumbers, reason(infinite))
    }

    @Test fun monetaryValuesRoundHalfUpToTwoDecimals() {
        // 3 x 0.1 is 0.30000000000000004 in double arithmetic; the bill must still show 0.30.
        val drifting = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.ELECTRICITY, previousReading = 0.0, currentReading = 3.0, unitPrice = 0.1
        )) as InvoiceEstimate.Outcome.Valid
        assertEquals(0.3, drifting.result.consumption, 0.0)
        assertEquals(0.3, drifting.result.total, 0.0)
        // A half piastre rounds up, not to even and not down.
        val half = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.ELECTRICITY, previousReading = 0.0, currentReading = 1.0, unitPrice = 0.005
        )) as InvoiceEstimate.Outcome.Valid
        assertEquals(0.01, half.result.consumption, 0.0)
    }

    @Test fun discountEqualToTheSubtotalYieldsZeroTotal() {
        // Pins today's behaviour: an exactly-zero bill is valid, not an error. Change the code and this fails.
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.MOBILE, unitPrice = 50.0, discount = 50.0
        )) as InvoiceEstimate.Outcome.Valid
        assertEquals(0.0, out.result.total, 0.0)
    }

    @Test fun readingsAreIgnoredForPackageUtilities() {
        // A package utility has no meter. Readings, even reversed ones, must not reject the bill.
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.INTERNET, previousReading = 10.0, currentReading = 5.0, unitPrice = 100.0
        )) as InvoiceEstimate.Outcome.Valid
        assertEquals(1.0, out.result.usage, 0.0)
        assertEquals(100.0, out.result.total, 0.0)
    }
}
