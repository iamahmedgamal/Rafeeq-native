package eg.rafeeq.app.abroad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TravelPrepTest {
    @Test fun destinationIsTrimmedAndWhitespaceCollapsed() {
        assertEquals("جنوب أفريقيا", TravelPrep.cleanDestination("  جنوب   أفريقيا  "))
    }

    @Test fun emptyDestinationIsRejected() {
        assertEquals("اكتب اسم البلد الأول", TravelPrep.destinationError("  "))
    }

    @Test fun nonEmptyDestinationNeverGetsAnInventedVisaStatus() {
        assertNull(TravelPrep.destinationError("ألمانيا"))
        assertEquals("لازم تتأكد من سفارة البلد قبل الحجز", TravelPrep.statusLabel("ألمانيا"))
    }
}
