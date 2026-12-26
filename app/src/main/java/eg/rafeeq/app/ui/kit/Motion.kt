package eg.rafeeq.app.ui.kit

import android.provider.Settings
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext


/** One observed setting per RafeeqTheme, rather than a cached read in every button. */
internal val LocalRafeeqReducedMotion = compositionLocalOf<Boolean?> { null }

@Composable
internal fun rememberSystemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read(): Boolean = MotionPolicy.reduced(runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f))
    val value = remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        // Layoutlib/standalone previews may not have a real main looper or settings observer.
        val observer = runCatching {
            Looper.getMainLooper()?.let { main ->
                object : ContentObserver(Handler(main)) {
                    override fun onChange(selfChange: Boolean) {
                        value.value = read()
                    }
                }
            }
        }.getOrNull()
        val registered = observer != null && runCatching {
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer,
            )
        }.isSuccess
        // Read again after registration so a change between the first read and registration is not lost.
        value.value = read()
        onDispose {
            if (registered && observer != null) runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
    return value.value
}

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
        // The host theme supplies one reactive value. Standalone kit previews remain usable.
        return LocalRafeeqReducedMotion.current ?: rememberSystemReducedMotion()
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


/** Optional, quiet motion must stop when the app is backgrounded, battery saver
 * is active or touch exploration is enabled. Observe changes only while composed. */
internal data class MotionEnvironment(val resumed: Boolean, val powerSave: Boolean, val touchExploration: Boolean)

@Composable
internal fun rememberMotionEnvironment(): MotionEnvironment {
    val localContext = LocalContext.current
    val context = localContext.applicationContext ?: localContext
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    val power = remember(context) {
        context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
    }
    val access = remember(context) {
        context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager
    }
    fun readResumed() = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    var resumed by remember(lifecycle) { mutableStateOf(readResumed()) }
    var powerSave by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    var touchExploration by remember(access) { mutableStateOf(access?.isTouchExplorationEnabled == true) }
    DisposableEffect(context, lifecycle, power, access) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            resumed = readResumed()
            powerSave = power?.isPowerSaveMode == true
            touchExploration = access?.isTouchExplorationEnabled == true
        }
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: android.content.Intent?) {
                powerSave = power?.isPowerSaveMode == true
            }
        }
        val touch = android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener { enabled ->
            touchExploration = enabled
        }
        lifecycle.addObserver(observer)
        val registered = runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context, receiver, android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.isSuccess
        val touchRegistered = runCatching { access?.addTouchExplorationStateChangeListener(touch) == true }.getOrDefault(false)
        resumed = readResumed()
        powerSave = power?.isPowerSaveMode == true
        touchExploration = access?.isTouchExplorationEnabled == true
        onDispose {
            lifecycle.removeObserver(observer)
            if (registered) runCatching { context.unregisterReceiver(receiver) }
            if (touchRegistered) runCatching { access?.removeTouchExplorationStateChangeListener(touch) }
        }
    }
    return MotionEnvironment(resumed, powerSave, touchExploration)
}
