package eg.rafeeq.app.dawn

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * The live camera for the Fajr check: a preview, a shutter, and a bitmap - nothing else.
 *
 * The spec is camera only (Ahmed via main, 28 Dec 2026): no gallery, no stored reference, no automatic matching in
 * the background. The person points the phone at the prayer rug or the washbasin and presses the shutter; this
 * surface hands back one frame and the screen decides what it means through [DawnLadder] and [DawnClassifier].
 *
 * Two failures are handled here because they would otherwise leave a ringing phone with nothing to press:
 *  - a refused camera permission asks again on the next attempt instead of failing silently;
 *  - a camera that will not open reports through [onUnavailable], and the screen keeps ringing.
 *
 * The torch is a plain toggle owned by the screen: Fajr is dark, so it starts on, and the spec makes it optional
 * rather than part of the check.
 */
@Composable
fun DawnPhotoSurface(
    shotRequest: Int,
    torch: Boolean,
    modifier: Modifier = Modifier,
    onFrame: (Bitmap?) -> Unit,
    onUnavailable: () -> Unit,
    onBound: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestFrame by rememberUpdatedState(onFrame)
    val latestUnavailable by rememberUpdatedState(onUnavailable)
    val latestBound by rememberUpdatedState(onBound)

    // A provider future that lands after the screen is gone must not bind a camera into a dead composition.
    val disposed = remember { AtomicBoolean(false) }
    var granted by rememberSaveable { mutableStateOf(permissionGranted(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        if (!allowed) latestUnavailable()
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    val executor = remember { Executors.newSingleThreadExecutor() }
    val provider = remember { AtomicReference<ProcessCameraProvider?>(null) }
    val bound = remember { AtomicReference<List<UseCase>>(emptyList()) }
    val camera = remember { AtomicReference<Camera?>(null) }
    val capture = remember { AtomicReference<ImageCapture?>(null) }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            runCatching { provider.get()?.unbind(*bound.get().toTypedArray()) }
            mainExecutor.execute { latestBound(false) }
            camera.set(null)
            capture.set(null)
            executor.shutdown()
        }
    }

    LaunchedEffect(torch) {
        runCatching { camera.get()?.cameraControl?.enableTorch(torch) }
    }

    // The shutter. A counter rather than a callback object: the screen says "take one now" by incrementing, and a
    // recomposition for any other reason never fires the camera.
    LaunchedEffect(shotRequest) {
        if (shotRequest <= 0) return@LaunchedEffect
        val useCase = capture.get()
        if (useCase == null) {
            // The camera never bound: say why in the log, and the screen turns the null frame into words.
            android.util.Log.i("RafeeqDawn", "capture failed: camera not bound")
            latestFrame(null)
            return@LaunchedEffect
        }
        android.util.Log.i("RafeeqDawn", "capture start")
        useCase.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bitmap = try {
                        upright(image)
                    } catch (e: Exception) {
                        null
                    } finally {
                        image.close()
                    }
                    if (disposed.get()) bitmap?.recycle() else mainExecutor.execute { latestFrame(bitmap) }
                }

                override fun onError(exception: ImageCaptureException) {
                    android.util.Log.i("RafeeqDawn", "capture failed: ${exception.imageCaptureError} ${exception.message ?: ""}")
                    if (!disposed.get()) mainExecutor.execute { latestFrame(null) }
                }
            },
        )
    }

    if (granted) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                val future = ProcessCameraProvider.getInstance(ctx)
                val fail = { previewView.post { latestUnavailable() } }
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
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    if (disposed.get()) return@addListener
                    runCatching {
                        cameraProvider.unbind(*bound.get().toTypedArray())
                        val boundCamera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture,
                        )
                        bound.set(listOf(preview, imageCapture))
                        camera.set(boundCamera)
                        capture.set(imageCapture)
                        // The screen may now promise a photo. Before this line a press has nothing to take one with,
                        // and saying «الكاميرا مش متاحة» while the preview is live is the lie main caught on the
                        // first press (29 Dec 2026).
                        mainExecutor.execute { latestBound(true) }
                        runCatching { boundCamera.cameraControl.enableTorch(torch) }
                    }.onFailure {
                        android.util.Log.i("RafeeqDawn", "camera bind failed: ${it.javaClass.simpleName} ${it.message ?: ""}")
                        mainExecutor.execute { latestBound(false) }
                        fail()
                    }
                }, mainExecutor)
                previewView
            },
        )
    } else {
        // Nothing to draw while the system dialog is up; an empty box keeps the layout from jumping when it lands.
        Box(modifier.fillMaxSize())
    }
}

/**
 * One captured frame, the right way up and small enough to classify quickly.
 *
 * The sensor's rotation is applied here rather than left to the model: a sideways rug is a different picture, and
 * the classification is a single forward pass that knows nothing about orientation. The longest side is capped at
 * [MAX_SIDE] because both passes scale to 224 anyway and a full-resolution frame only costs memory.
 */
private fun upright(image: ImageProxy): Bitmap? {
    val raw = image.toBitmap()
    val rotation = image.imageInfo.rotationDegrees
    val turned = if (rotation == 0) {
        raw
    } else {
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
            if (it !== raw) raw.recycle()
        }
    }
    val longest = maxOf(turned.width, turned.height)
    if (longest <= MAX_SIDE) return turned
    val scale = MAX_SIDE.toFloat() / longest
    val scaled = Bitmap.createScaledBitmap(
        turned,
        (turned.width * scale).toInt().coerceAtLeast(1),
        (turned.height * scale).toInt().coerceAtLeast(1),
        true,
    )
    if (scaled !== turned) turned.recycle()
    return scaled
}

private const val MAX_SIDE = 1024

/** True when the person has already granted the camera; false means the request is still to come. */
fun permissionGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
