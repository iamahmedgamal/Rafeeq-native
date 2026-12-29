package eg.rafeeq.app.services

import org.junit.Assert.*
import org.junit.Test

class ServiceJourneyAndCalcTest {
    @Test fun journeyRoundTripsAndComputesProgress() {
        val encoded = ServiceJourneyStore.encode(setOf(2, 0, 5))
        assertEquals("0,2,5", encoded)
        val parsed = ServiceJourneyStore.parse(encoded)
        assertEquals(setOf(0, 2, 5), parsed)
        assertEquals(2 to 4, ServiceJourneyStore.progress(parsed, 4))
    }

    @Test fun feeCalculatorParsesArabicAndLatinDigits() {
        assertEquals(1110.0, ServiceFeeCalculator.parseAmountEgp("1,110 ج.م")!!, 0.01)
        assertEquals(250.0, ServiceFeeCalculator.parseAmountEgp("٢٥٠ جنيه")!!, 0.01)
        assertNull(ServiceFeeCalculator.parseAmountEgp("مجاني"))

        val fees = listOf(
            ServiceFee("رسوم أساسية", "500 ج.م", "verified"),
            ServiceFee("استلام عاجل", "250 ج.م", "verified"),
            ServiceFee("ملاحظة", null, "unknown"),
        )
        val priced = ServiceFeeCalculator.extractPriced(fees)
        assertEquals(2, priced.size)
        assertEquals(750.0, ServiceFeeCalculator.total(priced, setOf(0, 1)), 0.01)
        assertEquals(500.0, ServiceFeeCalculator.total(priced, setOf(0)), 0.01)
    }
}
