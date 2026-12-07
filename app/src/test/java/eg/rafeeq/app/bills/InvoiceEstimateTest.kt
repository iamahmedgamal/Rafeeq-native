package eg.rafeeq.app.bills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceEstimateTest {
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

    @Test fun reversedMeterReadingsAreRejected() {
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.WATER, previousReading = 80.0, currentReading = 70.0, unitPrice = 2.0
        ))
        assertTrue(out is InvoiceEstimate.Outcome.Invalid)
    }

    @Test fun discountCannotMakeBillNegative() {
        val out = InvoiceEstimate.calculate(InvoiceEstimate.Input(
            utility = InvoiceEstimate.Utility.MOBILE, unitPrice = 50.0, discount = 60.0
        ))
        assertTrue(out is InvoiceEstimate.Outcome.Invalid)
    }
}
