package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.family.MedicalCard
import eg.rafeeq.app.family.ui.EmergencyCodeCard
import eg.rafeeq.app.qr.QrCode
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.ZoneId

/**
 * The rendered card, big enough to decode from pixels.
 *
 * The point of this snapshot is not the layout: it is the raster. The PNG it writes is fed to a decoder that
 * knows nothing about this codebase (opencv's QRCodeDetector), and the decoded text must equal the payload
 * exactly. That proves the encoder, the drawing, the module size and the quiet zone together, off the pixels.
 * It is not a camera: no perspective, blur or glare. A phone scan is still outstanding.
 *
 * The device is 800x600dp rather than 320dp on purpose: at 320dp a version-31 symbol lands at about 1.4 pixels
 * per module in the snapshot raster, which is below any decoder's budget. The layout rules are the same at both
 * widths (fill the card, square, four-module quiet zone); only the pixel count changes.
 *
 * The payload and the module matrix are written beside the images so the comparison is exact rather than
 * retyped, and so the matrix can be re-rendered at any scale if the raster itself is in question.
 *
 * Run it with: gradle :app:testDebugUnitTest --tests eg.rafeeq.app.EmergencyQrRasterShotTest
 * then: python3 app/src/test/resources/qr/decode_check.py
 */
class EmergencyQrRasterShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 1600, screenHeight = 1200, density = com.android.resources.Density.XHIGH
        )
    )

    // Every field at its limit: the payload that needs the largest version, the one the table extension fixed.
    private val card = mapOf(
        "bloodType" to "AB+",
        "allergies" to "بنسلين، فول سوداني، أسبرين، مكسرات، أجبان".repeat(8).take(200),
        "conditions" to "ربو، سكري، ضغط، حساسية صدر".repeat(10).take(200),
        "medicines" to "فنتولين، ميتفورمين 500 مجم، إنسولين".repeat(10).take(200),
        "contactName" to "منى عبد الرحمن محمد السيد",
        "contactPhone" to "01000000000"
    )

    private val payload = MedicalCard.buildQr("أحمد جمال", card, 168, 1_796_000_000_000L, ZoneId.of("Africa/Cairo"))!!

    private fun shot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(if (LocalIsDark.current) LocalRafeeq.current.night else LocalRafeeq.current.paper)
                    .padding(16.dp)
            ) {
                EmergencyCodeCard({ QrCode(it) }, payload.text, payload.expiresAt) {}
            }
        }
    }

    @Test fun rasterLight() {
        File("build/qr-payload.txt").writeText(payload.text)
        File("build/qr-matrix.txt").writeText(eg.rafeeq.app.qr.QrEncoder.encode(payload.text)!!.rows().joinToString("\n"))
        shot("emergency_qr_raster_light", false)
    }

    @Test fun rasterDark() = shot("emergency_qr_raster_dark", true)
}
