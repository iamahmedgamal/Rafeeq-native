package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The rule that decides what a scan was (main, 21 Dec 2026 — a camera that opened and never detected a QR).
 *
 * A product barcode is a GTIN and keeps the product path. Anything else — a link, a line of text, a Wi-Fi or
 * contact payload — is not a product code and must come back as null so the screen shows it as its own content
 * instead of dropping it. The old code applied this test to every scan and threw the payload away, which is why
 * a QR produced nothing at all.
 */
class BarcodeQrSplitTest {

    @Test fun aProductBarcodeIsAGtin() {
        // EAN-13 with a valid check digit.
        assertEquals("4006381333931", BarcodeLogic.gtinOrNull("4006381333931"))
        // The same digits arriving with spaces or Arabic-Indic digits are still the same barcode.
        assertEquals("4006381333931", BarcodeLogic.gtinOrNull("4006381333931 "))
        assertEquals("4006381333931", BarcodeLogic.gtinOrNull("٤٠٠٦٣٨١٣٣٣٩٣١"))
    }

    @Test fun aWrongCheckDigitIsNotAProductBarcode() {
        assertNull(BarcodeLogic.gtinOrNull("4006381333932"))
    }

    @Test fun aQrPayloadIsNotAProductBarcode() {
        assertNull(BarcodeLogic.gtinOrNull("https://rafeeq-eg.pages.dev/?p=power-horse"))
        assertNull(BarcodeLogic.gtinOrNull("باور هورس"))
        assertNull(BarcodeLogic.gtinOrNull("WIFI:S:Rafeeq;T:WPA;P:secret;;"))
        assertNull(BarcodeLogic.gtinOrNull(""))
        assertNull(BarcodeLogic.gtinOrNull(null))
    }
}
