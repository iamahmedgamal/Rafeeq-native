package eg.rafeeq.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** The report may name the screen and must never carry a value: this is the line that keeps that promise. */
class CrashReportsTest {

    @Test
    fun aScreenNameSurvives() {
        assertEquals("مواصلات/المترو", CrashReports.sanitizeRoute("مواصلات/المترو"))
        assertEquals("profile", CrashReports.sanitizeRoute("profile"))
    }

    @Test
    fun theQueryStringIsDropped() {
        assertEquals("transit", CrashReports.sanitizeRoute("transit?from=5&to=7&date=2026-12-13"))
    }

    @Test
    fun aRouteArgumentIsDropped() {
        assertEquals("expenses", CrashReports.sanitizeRoute("expenses:add"))
    }

    @Test
    fun anIdentifierBecomesADotDotDot() {
        assertEquals("…", CrashReports.sanitizeRoute("93f1a2b7c4"))
        assertEquals("vault/…", CrashReports.sanitizeRoute("vault/93f1a2b7c4"))
    }

    @Test
    fun anEmptyRouteSaysSoInsteadOfPrintingNothing() {
        assertEquals("غير معروفة", CrashReports.sanitizeRoute(""))
        assertEquals("غير معروفة", CrashReports.sanitizeRoute("   "))
    }
}
