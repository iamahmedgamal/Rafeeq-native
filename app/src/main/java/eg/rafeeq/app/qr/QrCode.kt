package eg.rafeeq.app.qr

import eg.rafeeq.app.i18n.HomeProfileChrome
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Draws an encoded symbol. Always dark modules on white, never on a themed surface: a scanner needs the
 * contrast, and an emergency card in dark mode must still scan.
 */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    val matrix = QrEncoder.encode(text)
    if (matrix == null) {
        // Legacy's failure line for a code that would not draw. With versions to 40 a medical card always fits,
        // so this is the guard rather than a path a filled card takes.
        Text(HomeProfileChrome.tr("تعذر رسم الرمز. جرّب تقصّر البيانات."), color = Color(0xFFB91C1C), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        return
    }
    val quiet = 4 // the four-module quiet zone the standard requires around the symbol
    val total = matrix.size + quiet * 2
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(8.dp)
    ) {
        val module = size.minDimension / total
        for (row in 0 until matrix.size) {
            for (col in 0 until matrix.size) {
                if (!matrix.dark(row, col)) continue
                drawRect(
                    color = Color.Black,
                    topLeft = Offset((col + quiet) * module, (row + quiet) * module),
                    size = Size(module + 0.5f, module + 0.5f) // a hair of overlap so seams do not show
                )
            }
        }
    }
}
