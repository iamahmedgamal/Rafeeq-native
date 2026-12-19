package eg.rafeeq.app.ui.kit

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Motion tokens (Muse review, 19 Dec): every state change animates between 160 and 240ms, a press
 * feedback between 90 and 120ms, and nothing animates at all when the phone asks for reduced
 * motion (Android's animator duration scale set to off). The scale is read from the system
 * setting, not a switch of our own, so the app follows the same control as the rest of the phone.
 */
object RafeeqMotion {
    const val PRESS = 100
    const val FAST = 160
    const val BASE = 200
    const val SLOW = 240

    /** True when the phone's animator duration scale is off (reduce motion). */
    @Composable
    fun reduced(): Boolean {
        val context = LocalContext.current
        return remember(context) {
            runCatching {
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            }.getOrDefault(false)
        }
    }

    @Composable
    fun <T> spec(durationMs: Int): FiniteAnimationSpec<T> {
        val reduce = reduced()
        return remember(durationMs, reduce) { if (reduce) snap() else tween(durationMs) }
    }
}
