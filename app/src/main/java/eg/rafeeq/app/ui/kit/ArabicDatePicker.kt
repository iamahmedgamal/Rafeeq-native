package eg.rafeeq.app.ui.kit

import android.content.res.Configuration
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import eg.rafeeq.app.i18n.Strings
import java.util.Locale

/**
 * Material's date picker, in the app's own language and direction (19 Dec screenshot).
 *
 * The app switches language inside itself, not through the system, so Compose's calendar kept the device locale:
 * an Arabic screen opened an English «Select date / December 2026» with the week running left to right, the 19th
 * sitting at the far LEFT of its row. The configuration here is what the picker reads its month names, weekday
 * letters, buttons and grid direction from, so it is set around the picker alone and nothing else changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArabicDatePicker(state: DatePickerState, modifier: Modifier = Modifier) {
    if (Strings.lang != "ar") {
        DatePicker(state = state, modifier = modifier)
        return
    }
    val base = LocalConfiguration.current
    val arabic = remember(base) {
        Configuration(base).apply {
            setLocale(Locale("ar", "EG"))
            setLayoutDirection(Locale("ar", "EG"))
        }
    }
    CompositionLocalProvider(
        LocalConfiguration provides arabic,
        LocalLayoutDirection provides LayoutDirection.Rtl,
    ) {
        DatePicker(state = state, modifier = modifier)
    }
}
