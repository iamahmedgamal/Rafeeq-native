package eg.rafeeq.app.family

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.family.ui.FamilyDialer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The first-aid card's call button. ACTION_DIAL opens the dialer with the number already typed, so no
 * CALL_PHONE permission is needed and the call is still the user's own tap on the dial button.
 */
class AndroidFamilyDialer(private val ctx: Context) : FamilyDialer {

    override fun available(): Boolean = true

    override suspend fun dial(number: String): Boolean = withContext(Dispatchers.Main) {
        try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.replace(" ", "")))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
            true
        } catch (e: Exception) {
            // No dialer on the device, or the number is not something a dialer accepts.
            false
        }
    }
}

@Composable
fun rememberFamilyDialer(): FamilyDialer {
    val ctx = LocalContext.current
    return remember { AndroidFamilyDialer(ctx) }
}
