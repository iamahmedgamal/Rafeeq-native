package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.pro.ManualPro
import eg.rafeeq.app.pro.ui.*
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.ui.ServiceListCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.ui.TripPlannerTab
import org.junit.Rule
import org.junit.Test

class Review462ShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(
        screenWidth = 720, screenHeight = 1800, density = Density.XHIGH))

    @Test fun services() = paparazzi.snapshot("services462") {
        RafeeqTheme {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                listOf("استخراج شهادة تحركات", "استخراج جواز سفر", "تجديد جواز السفر").forEachIndexed { i, name ->
                    val service = GovernmentService("example$i", name, "", "", "", "", "", "مكتب الجوازات",
                        emptyList(), emptyList(), emptyList(), "")
                    ServiceListCard(service, reminder = {
                        RfChip(if (i == 1) "إلغاء التذكير" else "ذكّرني", i == 1) {}
                    }) {}
                }
            }
        }
    }

    @Test fun journey() = paparazzi.snapshot("journey462") {
        RafeeqTheme {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                TripPlannerTab(TransitRepo.load(androidx.compose.ui.platform.LocalContext.current), "القاهرة", "الإسكندرية")
            }
        }
    }
}
