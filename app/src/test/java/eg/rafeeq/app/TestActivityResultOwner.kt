package eg.rafeeq.app

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat

/**
 * Paparazzi has no Activity, so a screen that registers a photo picker throws before it draws a pixel
 * ("No ActivityResultRegistryOwner was provided"). That is the harness, not the screen: on a phone the picker
 * exists and the tab renders. This supplies an owner whose registry accepts a launch and never answers, which is
 * exactly what a render needs, so the labs tab can be photographed instead of being reported as broken.
 */
private class SilentRegistry : ActivityResultRegistry() {
    override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
        // A render never taps the button, so nothing is launched and nothing needs to answer.
    }
}

private val silentOwner = object : ActivityResultRegistryOwner {
    override val activityResultRegistry: ActivityResultRegistry = SilentRegistry()
}

@Composable
fun WithActivityResults(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalActivityResultRegistryOwner provides silentOwner) { content() }
}
