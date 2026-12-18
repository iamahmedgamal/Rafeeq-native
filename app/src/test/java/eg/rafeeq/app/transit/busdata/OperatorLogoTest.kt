package eg.rafeeq.app.transit.busdata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OperatorLogoTest {

    @Test
    fun `verified real logos show in header`() {
        assertEquals("logos/cairo_metro.png", OperatorLogoRegistry.headerLogo("cairo_metro"))
        assertEquals("logos/green_bus.png", OperatorLogoRegistry.headerLogo("green_bus"))
        assertEquals("logos/mwasalat_misr.png", OperatorLogoRegistry.headerLogo("mwasalat_misr"))
        assertEquals("logos/blue_bus.png", OperatorLogoRegistry.headerLogo("blue_bus"))
    }

    @Test
    fun `cta has no official logo so header is text only`() {
        assertNull(OperatorLogoRegistry.headerLogo("cta"))
    }

    @Test
    fun `unknown operator gets no substitute mark`() {
        assertNull(OperatorLogoRegistry.headerLogo("microbus_unknown"))
        assertNull(OperatorLogoRegistry.entry("microbus_unknown"))
    }

    @Test
    fun `unverified entry never displays even with an asset`() {
        val entry = OperatorLogoEntry(
            operatorKey = "x",
            operatorNameAr = "س",
            assetPath = "logos/x.png",
            sourceUrl = "https://example.invalid",
            verified = false,
        )
        assertNull(entry.headerLogoAsset())
    }

    @Test
    fun `verified entry without asset displays nothing`() {
        val entry = OperatorLogoEntry(
            operatorKey = "x",
            operatorNameAr = "س",
            assetPath = null,
            sourceUrl = null,
            verified = true,
        )
        assertNull(entry.headerLogoAsset())
    }

    @Test
    fun `placement is header only for every entry`() {
        listOf("cairo_metro", "green_bus", "mwasalat_misr", "blue_bus", "cta")
            .forEach { key ->
                assertEquals(
                    LogoPlacement.HEADER_ONLY,
                    OperatorLogoRegistry.entry(key)?.placement,
                )
            }
    }
}
