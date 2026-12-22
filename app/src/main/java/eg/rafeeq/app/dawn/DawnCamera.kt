package eg.rafeeq.app.dawn

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay

/**
 * The wire from the camera to [DawnVerification] — and nothing else.
 *
 * Three layers, deliberately split so that every layer that can be wrong is a pure function a
 * JVM test can hold, and the only part left on the device is the one that genuinely needs a
 * sensor:
 *
 *  1. [DawnYuv] — YUV_420_888 bytes (any row stride, any pixel stride, planar or interleaved)
 *     to packed ARGB. Pure arithmetic.
 *  2. [DawnRotation] — the frame turned upright by `imageInfo.rotationDegrees`. Pure.
 *  3. [DawnFrames.frame] — those two plus [DawnImage.resized] to the 192 px the matcher was
 *     calibrated at: the exact pipeline every frame takes. Pure, so a test can feed a synthetic
 *     scene in as camera bytes and see what the matcher is actually given.
 *
 * [DawnCameraAnalyzer] is the thin Android shell around them, and [DawnCameraPreview] is the
 * CameraX lifecycle + permission wiring — the same shape as the barcode scanner in
 * `products/ui/BarcodeScan.kt`, which is the one camera path in this app already proven on a
 * phone: provider future, KEEP_ONLY_LATEST, one background executor, everything released in
 * onDispose.
 *
 * The rule this file exists to keep (main, 21 Dec 2026): every failure anywhere — no camera,
 * permission refused, a frame that cannot be read, an exception, a timeout, a camera that opens
 * and never delivers a frame — ends in [DawnOutcome.EMERGENCY]. Nothing here may leave a person
 * standing in front of a ringing phone. The matcher already fails open on its side
 * ([DawnThresholds.GIVE_UP_AFTER_MS], [DawnThresholds.UNUSABLE_MS_BEFORE_GIVING_UP]); this
 * file's job is to make sure no failure in front of it can hide a frame from it forever.
 *
 * Live camera only. There is no gallery import and no file path in this file, on purpose: a
 * stored picture of the bathroom is exactly what the check is meant not to accept.
 */

/**
 * YUV_420_888 → ARGB.
 *
 * BT.601 video range (the matrix and the 16..235 / 16..240 scaling every Android camera
 * delivers). The same conversion must be used for the frame a place is registered from and the
 * frame it is later checked against: the descriptor carries HSV histograms, so a different
 * matrix on the two sides would read as a different room.
 *
 * Strides are honoured rather than assumed. The camera pads every row (rowStride > width), and
 * the chroma planes are interleaved on almost every device (pixelStride 2, U and V sharing one
 * buffer), so reading `width * height` bytes and treating them as packed would shear the picture
 * and score the right room as a different one.
 */
object DawnYuv {

    /**
     * [maxSide] shrinks while decoding. Building the full frame first and resizing afterwards cost a 640x480
     * camera frame 1.2 MB of Ints before 90% of it was thrown away - on the launch path of a ringing alarm, on a
     * phone that may be anything. The sampler below reads the source at the position each output pixel needs, so
     * the big array never exists. [maxSide] 0 means "the whole frame", which is what the tests use.
     */
    fun toArgb(
        y: ByteArray,
        u: ByteArray,
        v: ByteArray,
        width: Int,
        height: Int,
        yRowStride: Int,
        yPixelStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int,
        maxSide: Int = 0,
    ): DawnImage {
        require(width > 0 && height > 0) { "frame is ${width}x$height" }
        require(yRowStride >= 1 && uvRowStride >= 1) { "row stride $yRowStride/$uvRowStride" }
        require(yPixelStride >= 1 && uvPixelStride >= 1) { "pixel stride $yPixelStride/$uvPixelStride" }

        // The luma plane is the frame: if it does not hold width x height pixels the frame is
        // broken and no amount of guessing at the rest will fix it. (The analyzer turns this
        // throw into EMERGENCY, which is the point.)
        val lastLuma = (height - 1) * yRowStride + (width - 1) * yPixelStride
        require(lastLuma < y.size) { "luma plane ${y.size} bytes, ${width}x$height needs ${lastLuma + 1}" }

        val chromaCols = (width + 1) / 2
        // A plane too short to hold even its first row is broken (the check above). A plane that
        // ends a byte or two short of its last row on an odd-sized frame is a rounding edge, so
        // the tail clamps instead of throwing: aborting the frame would open the alarm over a
        // pixel nobody can see.
        val lastChroma = (chromaCols - 1) * uvPixelStride
        require(lastChroma < u.size && lastChroma < v.size) {
            "chroma planes ${u.size}/${v.size} bytes, need ${lastChroma + 1}"
        }
        val uLast = u.size - 1
        val vLast = v.size - 1

        val longest = maxOf(width, height)
        val scale = if (maxSide in 1 until longest) maxSide.toFloat() / longest else 1f
        val outW = if (scale == 1f) width else maxOf(1, (width * scale).toInt())
        val outH = if (scale == 1f) height else maxOf(1, (height * scale).toInt())
        val out = IntArray(outW * outH)
        for (row in 0 until outH) {
            // Exactly the integer sampling DawnImage.resized uses, so the frame the matcher sees is the frame it
            // saw before the shrink moved into the decode - no pixel drifts by a sub-pixel choice.
            val sy = if (scale == 1f) row else (row * height / outH).coerceIn(0, height - 1)
            val yBase = sy * yRowStride
            val cBase = (sy / 2) * uvRowStride
            val outBase = row * outW
            for (col in 0 until outW) {
                val sx = if (scale == 1f) col else (col * width / outW).coerceIn(0, width - 1)
                val luma = y[yBase + sx * yPixelStride].toInt() and 0xFF
                val c = cBase + (sx / 2) * uvPixelStride
                val cb = (u[if (c < uLast) c else uLast].toInt() and 0xFF) - 128
                val cr = (v[if (c < vLast) c else vLast].toInt() and 0xFF) - 128
                out[outBase + col] = rgb(luma, cb, cr)
            }
        }
        return DawnImage(outW, outH, out)
    }

    /** The inverse of the camera's own encoder, in integers: 1.164 / 1.596 / 0.813 / 0.391 / 2.018, x256. */
    private fun rgb(luma: Int, cb: Int, cr: Int): Int {
        val l = (luma - 16).coerceAtLeast(0)
        val r = clamp((298 * l + 409 * cr + 128) shr 8)
        val g = clamp((298 * l - 100 * cb - 208 * cr + 128) shr 8)
        val b = clamp((298 * l + 516 * cb + 128) shr 8)
        return DawnImage.rgb(r, g, b)
    }

    private fun clamp(v: Int): Int = if (v < 0) 0 else if (v > 255) 255 else v
}

/**
 * The frame turned upright.
 *
 * `ImageInfo.rotationDegrees` is how far the buffer must be turned clockwise to be the way the
 * person is holding the phone, and CameraX reports it for every frame because the sensor is
 * mounted sideways on most devices. Dropping it would hand the matcher a sideways room: the
 * histograms are per grid cell, so left and right swap and the registered place scores like a
 * different one.
 */
object DawnRotation {

    fun rotate(src: DawnImage, degrees: Int): DawnImage {
        val turn = quarterTurns(degrees)
        if (turn == 0) return src
        val w = src.width
        val h = src.height
        val outW = if (turn == 2) w else h
        val outH = if (turn == 2) h else w
        val out = IntArray(outW * outH)
        for (y in 0 until h) {
            val rowBase = y * w
            for (x in 0 until w) {
                val p = src.argb[rowBase + x]
                when (turn) {
                    1 -> out[x * outW + (h - 1 - y)] = p
                    2 -> out[(h - 1 - y) * w + (w - 1 - x)] = p
                    else -> out[(w - 1 - x) * outW + y] = p
                }
            }
        }
        return DawnImage(outW, outH, out)
    }

    /**
     * 0, 90, 180 or 270. CameraX only ever reports those, and anything else snaps to the nearest
     * quarter turn instead of throwing: a frame the camera labelled oddly is still a frame, and
     * a wrong turn is a wrong score, not a stuck alarm.
     */
    private fun quarterTurns(degrees: Int): Int {
        val d = ((degrees % 360) + 360) % 360
        return (((d + 45) / 90) % 4)
    }
}

/**
 * One frame, from planes to the 192 px image the matcher was calibrated at.
 *
 * The order is the camera's own: decode, shrink, turn. Shrinking before turning is the cheap
 * order (a 192 px frame is 37k pixels either way, but the resize is nearest-neighbour and
 * axis-aligned, so it commutes with a quarter turn exactly). [DawnImage.resized] keeps the
 * aspect ratio and caps the longest side, and [DawnDescriptors.describe] then re-checks the same
 * cap — a no-op on an already-shrunk frame, and a guard if a caller ever hands one over whole.
 */
object DawnFrames {

    fun frame(
        y: ByteArray,
        u: ByteArray,
        v: ByteArray,
        width: Int,
        height: Int,
        yRowStride: Int,
        yPixelStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int,
        rotationDegrees: Int,
    ): DawnImage {
        val small = DawnYuv.toArgb(
            y = y,
            u = u,
            v = v,
            width = width,
            height = height,
            yRowStride = yRowStride,
            yPixelStride = yPixelStride,
            uvRowStride = uvRowStride,
            uvPixelStride = uvPixelStride,
            maxSide = DawnDescriptor.WORK_SIDE,
        )
        return DawnRotation.rotate(small, rotationDegrees)
    }

    /**
     * The same pipeline, from a live frame. Reads each plane's own bytes: on an interleaved
     * device the U and V planes are two views of one buffer at different offsets, and reading
     * them separately is what keeps that correct without a format table.
     *
     * Throws on anything it cannot read. [DawnCameraAnalyzer] turns that into EMERGENCY.
     */
    fun fromProxy(image: ImageProxy): DawnImage {
        require(image.format == ImageFormat.YUV_420_888) { "camera format ${image.format}" }
        val planes = image.planes
        require(planes.size >= 3) { "camera frame has ${planes.size} planes" }
        return frame(
            y = planes[0].bytes(),
            u = planes[1].bytes(),
            v = planes[2].bytes(),
            width = image.width,
            height = image.height,
            yRowStride = planes[0].rowStride,
            yPixelStride = planes[0].pixelStride,
            uvRowStride = planes[1].rowStride,
            uvPixelStride = planes[1].pixelStride,
            rotationDegrees = image.imageInfo.rotationDegrees,
        )
    }

    private fun ImageProxy.PlaneProxy.bytes(): ByteArray {
        // duplicate() so the ImageProxy keeps its own buffer position; the proxy is closed by
        // the caller and its buffers are recycled, so nothing here may hold on to them.
        val buffer = buffer.duplicate()
        val out = ByteArray(buffer.remaining())
        buffer.get(out)
        return out
    }
}

/**
 * One frame through the whole chain, with every way it can fail mapped to one answer.
 *
 * `Throwable`, not `Exception`: an OutOfMemoryError on a big frame, or a broken vendor decoder,
 * is exactly the kind of failure that must not leave the alarm ringing. There is no failure in
 * this function that is worth keeping a person in front of a phone for.
 */
object DawnCameraLoop {

    fun outcomeOf(frame: () -> DawnImage, verification: DawnVerification, nowMs: Long): DawnOutcome =
        try {
            verification.onFrame(frame(), nowMs)
        } catch (t: Throwable) {
            DawnOutcome.EMERGENCY
        }
}

/**
 * The analyzer CameraX calls on its own thread.
 *
 * It stops the moment the answer is final — MATCH or EMERGENCY — and keeps closing frames
 * afterwards without converting them, so a screen that has already opened the alarm is not still
 * spending the phone's battery on 192 px arithmetic behind it.
 */
class DawnCameraAnalyzer(
    private val verification: DawnVerification,
    private val onOutcome: (DawnOutcome) -> Unit,
    private val nowMs: () -> Long = { SystemClock.elapsedRealtime() },
) : ImageAnalysis.Analyzer {

    @Volatile
    private var finished = false

    override fun analyze(image: ImageProxy) {
        if (finished) {
            runCatching { image.close() }
            return
        }
        val outcome = DawnCameraLoop.outcomeOf(
            frame = { DawnFrames.fromProxy(image) },
            verification = verification,
            nowMs = nowMs(),
        )
        runCatching { image.close() }
        if (outcome == DawnOutcome.MATCH || outcome == DawnOutcome.EMERGENCY) finished = true
        onOutcome(outcome)
    }

    /** The screen is going away, or the alarm is already open: stop converting frames. */
    fun stop() {
        finished = true
    }
}

/**
 * The camera surface the dawn screen draws, and the only place in this file that touches a
 * lifecycle.
 *
 * Same wiring as the barcode scanner: the permission is requested once, the provider is fetched
 * asynchronously, analysis keeps only the latest frame, and everything is released in onDispose.
 * What differs is what a failure means. For the scanner a dead camera is a hint and manual entry
 * still works; here a dead camera, a refused permission or a provider that never comes up is
 * [DawnOutcome.EMERGENCY], because the alternative is a person holding a ringing phone.
 *
 * Two failures are covered that the matcher cannot see by itself:
 *  - a camera that opens and never delivers a frame (no frame ever reaches
 *    [DawnVerification.onFrame], so its own deadline never runs) — the watchdog below reports
 *    EMERGENCY at the same deadline, measured from the moment this surface appeared;
 *  - a permission the person refuses, which CameraX would otherwise sit and wait on.
 *
 * [torch] defaults to on: Fajr is dark, and a dark frame is UNCLEAR until the attempt runs out.
 * The light is what makes the check possible at all; the screen can turn it off if the product
 * call is the other way.
 */
@Composable
fun DawnCameraPreview(
    verification: DawnVerification,
    modifier: Modifier = Modifier,
    torch: Boolean = true,
    onOutcome: (DawnOutcome) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOutcome by rememberUpdatedState(onOutcome)

    // Final answers are delivered once. Everything else (UNCLEAR, NO_MATCH) is the screen's to
    // render as often as it likes.
    val settled = remember { AtomicBoolean(false) }
    // A provider future that lands after the screen is gone used to keep running: it bound a camera, turned the
    // torch on and reported an outcome into a composition that no longer exists (P1, 22 Dec review).
    val disposed = remember { AtomicBoolean(false) }

    fun report(outcome: DawnOutcome) {
        if (disposed.get()) return
        val final = outcome == DawnOutcome.MATCH || outcome == DawnOutcome.EMERGENCY
        if (final && !settled.compareAndSet(false, true)) return
        latestOutcome(outcome)
    }

    // Kept across a configuration change: re-asking for a permission the person already granted flashed the system
    // dialog on every rotation.
    var granted by rememberSaveable { mutableStateOf(DawnCamera.permissionGranted(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        if (!allowed) report(DawnOutcome.EMERGENCY)
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    // The no-frames watchdog. The matcher's own deadline only runs on a frame, so a camera that
    // opens and stays silent would hold the alarm open forever; one second past the matcher's
    // own deadline, this opens it instead.
    LaunchedEffect(verification) {
        delay(DawnThresholds.GIVE_UP_AFTER_MS + 1_000L)
        report(DawnOutcome.EMERGENCY)
    }

    val executor = remember { Executors.newSingleThreadExecutor() }
    val provider = remember { AtomicReference<ProcessCameraProvider?>(null) }
    // Only the two use cases this surface bound. `unbindAll()` used to kill every camera in the process, which is
    // the barcode screen's camera when the two overlap in a transition (P1, 22 Dec review).
    val bound = remember { AtomicReference<List<UseCase>>(emptyList()) }
    val camera = remember { AtomicReference<Camera?>(null) }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analyzer = remember(verification, mainExecutor) {
        DawnCameraAnalyzer(
            verification = verification,
            onOutcome = { outcome -> mainExecutor.execute { report(outcome) } },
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

    // The torch follows the parameter, not just the factory: the screen can turn the light off after the first
    // frame, and a factory-only read left it on (P2, 22 Dec review).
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
                // Every failure below is posted, never called inline: the provider future is
                // usually already complete by the second time this surface appears, so its
                // listener would otherwise run inside composition and report from there.
                val fail = { previewView.post { report(DawnOutcome.EMERGENCY) } }
                future.addListener({
                    // get() rethrows a failed provider init (no camera, provider died): that is
                    // the alarm opening, not a crash.
                    val cameraProvider = runCatching { future.get() }.getOrNull()
                    if (cameraProvider == null) {
                        fail()
                        return@addListener
                    }
                    provider.set(cameraProvider)
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    // No resolution is requested: ImageAnalysis already defaults to 640x480,
                    // which is the cheapest frame that still survives the shrink to 192 px.
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor, analyzer)
                    if (disposed.get()) {
                        // The surface went away while the provider was starting: bind nothing.
                        return@addListener
                    }
                    runCatching {
                        // This surface's own two use cases only, never the whole process's cameras.
                        cameraProvider.unbind(*bound.get().toTypedArray())
                        val boundCamera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                        bound.set(listOf(preview, analysis))
                        camera.set(boundCamera)
                        // No flash on the device, or a torch another app holds: the frame still
                        // comes through, so this failure is not worth the alarm.
                        runCatching { boundCamera.cameraControl.enableTorch(torch) }
                    }.onFailure { fail() }
                }, mainExecutor)
                previewView
            },
        )
    } else {
        // Nothing to draw while the system dialog is up, and a refusal has already opened the
        // alarm. An empty box keeps the layout from jumping when the permission lands.
        Box(modifier.fillMaxSize())
    }
}

object DawnCamera {

    /** True when the person has already granted the camera; false means the request is still to come. */
    fun permissionGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
}
