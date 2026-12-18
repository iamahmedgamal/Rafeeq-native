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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.resources.Density
import eg.rafeeq.app.ui.theme.Alexandria
import org.junit.Rule
import org.junit.Test

/**
 * Which strings can actually draw an Arabic-Indic zero, and whether what comes out is the font's own glyph or a
 * notdef box. The last two rows are the control: a private-use character that no font carries, drawn in the same
 * style, so the notdef shape can be compared with the zero.
 */
class NumeralProbeShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = Density.XXHIGH)
    )

    @Test fun numeralProbe() = paparazzi.snapshot("numeral_probe") {
        val big = TextStyle(fontSize = 90.sp, fontWeight = FontWeight.Bold, color = Color.White, localeList = LocaleList("ar"))
        Column(Modifier.fillMaxSize().background(Color(0xFF0F766E)).padding(16.dp)) {
            Row(Modifier.padding(vertical = 2.dp)) {
                Text("٠ ", style = big, fontFamily = Alexandria)
                Text("١٠ ", style = big, fontFamily = Alexandria)
                Text("٣٣ ", style = big, fontFamily = Alexandria)
                Text("0", style = big, fontFamily = Alexandria)
            }
            Row(Modifier.padding(vertical = 2.dp)) {
                // Control: a private-use code point nothing carries, so this is what notdef looks like here.
                Text("\uE000 ", style = big, fontFamily = Alexandria)
                Text("٠", style = big, fontFamily = FontFamily.Default)
                Text("0", style = big, fontFamily = FontFamily.Default)
            }
        }
    }
}
