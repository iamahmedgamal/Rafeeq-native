package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.MedicalCard
import eg.rafeeq.app.family.ui.EmergencyCodeCard
import eg.rafeeq.app.family.ui.EmergencyTab
import eg.rafeeq.app.family.ui.FamilyTab
import eg.rafeeq.app.family.ui.FamilyUi
import eg.rafeeq.app.qr.QrCode
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId

/**
 * The emergency tab with the native QR renderer, at 320dp, light and dark.
 *
 * The snapshot harness cannot press "اعرض رمز QR" - this build has no compose-ui-test dependency and no network
 * to add one - so the code is rendered the way the screen renders it, through [EmergencyCodeCard] with a real
 * medical-card payload, and the tab above it is the tab as it opens.
 */
class EmergencyQrShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2600, density = com.android.resources.Density.XHIGH
        )
    )

    private fun ui() = FamilyUi(
        members = listOf(FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21")),
        selId = "self",
        tab = FamilyTab.EMERGENCY
    )

    private val card = mapOf(
        "bloodType" to "O+",
        "allergies" to "بنسلين، فول سوداني",
        "conditions" to "ربو",
        "medicines" to "فنتولين",
        "contactName" to "منى",
        "contactPhone" to "01000000000"
    )

    private val payload = MedicalCard.buildQr("أحمد", card, 24, 1_796_000_000_000L, ZoneId.of("Africa/Cairo"))!!

    private fun tab(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            val p = LocalRafeeq.current
            Column(Modifier.background(if (LocalIsDark.current) p.night else p.paper)) {
                EmergencyTab(ui(), if (LocalIsDark.current) Color.White else p.nile, {}, qr = { QrCode(it) })
            }
        }
    }

    private fun code(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Column(Modifier.background(if (LocalIsDark.current) LocalRafeeq.current.night else LocalRafeeq.current.paper).padding(16.dp)) {
                EmergencyCodeCard({ QrCode(it) }, payload.text, payload.expiresAt) {}
            }
        }
    }

    @Test fun tabLight() = tab("emergency_320", false)
    @Test fun tabDark() = tab("emergency_320_dark", true)
    @Test fun codeLight() = code("emergency_qr_320", false)
    @Test fun codeDark() = code("emergency_qr_320_dark", true)
}
