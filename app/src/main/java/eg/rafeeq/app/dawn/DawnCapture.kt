package eg.rafeeq.app.dawn

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * The camera surface for the first morning, when there is nothing to compare against yet.
 *
 * [DawnCameraPreview] needs a registered place to judge a frame against, so it cannot be the surface that takes
 * the first photo. This one asks a smaller question: is this frame good enough to *be* the reference? Three usable
 * frames held for a second, the same quality gate the matcher uses, and then the descriptor is handed back once.
 *
 * It promises nothing on screen and shows nothing about the escape: the screen owns the words.
 */
class DawnCaptureAnalyzer(
    private val onDescriptor: (DawnDescriptor) -> Unit,
    private val onUnavailable: () -> Unit,
    private val nowMs: () -> Long = { SystemClock.elapsedRealtime() },
) : ImageAnalysis.Analyzer {

    @Volatile
    private var finished = false
    private var streak = 0
    private var streakStartedAtMs = 0L
    private var unusableSinceMs = -1L

    override fun analyze(image: ImageProxy) {
        if (finished) {
            runCatching { image.close() }
            return
        }
        try {
            val frame = DawnFrames.fromProxy(image)
            val now = nowMs()
            val quality = DawnQualityMeter.measure(frame)
            if (!quality.usable) {
                streak = 0
                if (unusableSinceMs < 0L) unusableSinceMs = now
                if (now - unusableSinceMs >= DawnThresholds.UNUSABLE_MS_BEFORE_GIVING_UP) {
                    finished = true
                    onUnavailable()
                }
                return
            }
            unusableSinceMs = -1L
            if (streak == 0) streakStartedAtMs = now
            streak++
            val held = now - streakStartedAtMs >= DawnThresholds.CONSECUTIVE_HOLD_MS
            if (streak >= DawnThresholds.CONSECUTIVE_FRAMES && held) {
                finished = true
                // Described from the frame that passed, not from a later one: what is stored is what was accepted.
                onDescriptor(DawnDescriptors.describe(frame))
            }
        } catch (t: Throwable) {
            // A frame that cannot be read is not a reason to trap anyone; the screen asks again.
            finished = true
            onUnavailable()
        } finally {
            runCatching { image.close() }
        }
    }

    fun stop() {
        finished = true
    }
}

/**
 * Live camera, quality-gated, one descriptor out. Same wiring as [DawnCameraPreview]: permission asked once, the
 * provider fetched asynchronously, only this surface's use cases bound, everything released in onDispose.
 */
@Composable
fun DawnCapturePreview(
    modifier: Modifier = Modifier,
    torch: Boolean = true,
    onDescriptor: (DawnDescriptor) -> Unit,
    onUnavailable: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestDescriptor by rememberUpdatedState(onDescriptor)
    val latestUnavailable by rememberUpdatedState(onUnavailable)
    val disposed = remember { AtomicBoolean(false) }
    val settled = remember { AtomicBoolean(false) }

    fun reportDescriptor(d: DawnDescriptor) {
        if (disposed.get() || !settled.compareAndSet(false, true)) return
        latestDescriptor(d)
    }

    fun reportUnavailable() {
        if (disposed.get() || !settled.compareAndSet(false, true)) return
        latestUnavailable()
    }

    var granted by rememberSaveable { mutableStateOf(DawnCamera.permissionGranted(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        if (!allowed) reportUnavailable()
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    val executor = remember { Executors.newSingleThreadExecutor() }
    val provider = remember { AtomicReference<ProcessCameraProvider?>(null) }
    val bound = remember { AtomicReference<List<UseCase>>(emptyList()) }
    val camera = remember { AtomicReference<Camera?>(null) }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analyzer = remember(mainExecutor) {
        DawnCaptureAnalyzer(
            onDescriptor = { d -> mainExecutor.execute { reportDescriptor(d) } },
            onUnavailable = { mainExecutor.execute { reportUnavailable() } },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            analyzer.stop()
            runCatching { provider.get()?.unbind(*bound.get().toTypedArray()) }
            camera.set(null)
            executor.shutdown()
        }
    }

    LaunchedEffect(torch) {
        runCatching { camera.get()?.cameraControl?.enableTorch(torch) }
    }

    if (granted) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val future = ProcessCameraProvider.getInstance(ctx)
                val fail = { previewView.post { reportUnavailable() } }
                future.addListener({
                    val cameraProvider = runCatching { future.get() }.getOrNull()
                    if (cameraProvider == null) {
                        fail()
                        return@addListener
                    }
                    provider.set(cameraProvider)
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor, analyzer)
                    if (disposed.get()) return@addListener
                    runCatching {
                        cameraProvider.unbind(*bound.get().toTypedArray())
                        val boundCamera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                        bound.set(listOf(preview, analysis))
                        camera.set(boundCamera)
                        runCatching { boundCamera.cameraControl.enableTorch(torch) }
                    }.onFailure { fail() }
                }, mainExecutor)
                previewView
            },
        )
    } else {
        Box(modifier.fillMaxSize())
    }
}
