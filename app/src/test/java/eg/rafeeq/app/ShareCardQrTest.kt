package eg.rafeeq.app

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import eg.rafeeq.app.share.ShareCardQr
import eg.rafeeq.app.share.ShareCards
import org.junit.Assert.*
import org.junit.Test

class ShareCardQrTest {
    @Test fun decodedPixelsCarryExactCanonicalLandingAndWhiteQuietZone() {
        val p = ShareCardQr.pixels(5)!!
        val quiet = ShareCardQr.QUIET_MODULES * 5
        for (r in 0 until p.size) for (c in 0 until p.size) {
            if (r < quiet || c < quiet || r >= p.size-quiet || c >= p.size-quiet) assertEquals(-1,p.argb[r*p.size+c])
        }
        val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(p.size,p.size,p.argb))))
        assertEquals(ShareCards.DOWNLOAD_URL, decoded.text)
        assertFalse(decoded.text.contains(".apk"))
    }
}
