package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.resources.Density
import eg.rafeeq.app.ui.theme.Alexandria
import org.junit.Rule
import org.junit.Test

/**
 * Which strings can actually draw an Arabic-Indic zero: the digit alone, in a pair, spaced, and with an ASCII
 * zero beside it for comparison, all in the app's own family at the counter's size.
 */
class NumeralProbeShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = Density.XXHIGH)
    )

    @Test fun numeralProbe() = paparazzi.snapshot("numeral_probe") {
        val style = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, localeList = LocaleList("ar"))
        Column(Modifier.fillMaxSize().background(Color(0xFF0F766E)).padding(24.dp)) {
            for ((label, value) in listOf(
                "arabic zero alone" to "\u0660",
                "arabic 10" to "\u0661\u0660",
                "arabic zero twice" to "\u0660 \u0660",
                "arabic 33" to "\u0663\u0663",
                "ascii zero" to "0",
                "ascii 10" to "10"
            )) {
                Row(Modifier.padding(vertical = 6.dp)) {
                    Text("$label: ", fontSize = 18.sp, color = Color(0xFFBDD), fontFamily = Alexandria)
                    Text(value, style = style, fontFamily = Alexandria)
                }
            }
        }
    }
}
