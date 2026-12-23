package eg.rafeeq.app.ui.kit

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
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

    /**
     * Muse's curve (23 Dec): CubicBezier(0.22, 1, 0.36, 1) instead of a linear tween — an ease-out that settles
     * rather than stopping dead. The three durations are the ones she named: 220 for a colour change (a button's
     * family or selected state), 260 for something that opens (an office card), 90 for the tab bar's tint and fill,
     * which changes on every tap and must not lag behind the finger. Reduce motion still collapses it to a snap.
     *
     * The spring she rejected (0.78 / 560) is not here on purpose: it overshoots and rings, which is the opposite
     * of the calm the rest of the app is built on.
     */
    const val SMOOTH_MS = 220
    const val SMOOTH_SLOW_MS = 260
    const val SMOOTH_FAST_MS = 90
    private val SMOOTH = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    @Composable
    fun <T> smoothSpec(durationMs: Int = SMOOTH_MS): FiniteAnimationSpec<T> {
        val reduce = reduced()
        return remember(durationMs, reduce) { if (reduce) snap() else tween(durationMs, easing = SMOOTH) }
    }

    /**
     * The spring (Ahmed, 23 Dec: he decides, muse advises): damping 0.78, stiffness 560, for the transitions where
     * movement is the point — something opening, or a mark growing. Colours stay on [smoothSpec]; a spring on a
     * colour settles in the same place but reads as a wobble. Reduce motion still collapses it to a snap.
     */
    const val SPRING_DAMPING = 0.78f
    const val SPRING_STIFFNESS = 560f

    @Composable
    fun <T> springSpec(
        dampingRatio: Float = SPRING_DAMPING,
        stiffness: Float = SPRING_STIFFNESS,
    ): FiniteAnimationSpec<T> {
        val reduce = reduced()
        return remember(dampingRatio, stiffness, reduce) {
            if (reduce) snap() else spring(dampingRatio = dampingRatio, stiffness = stiffness)
        }
    }
}
