package eg.rafeeq.app.dawn

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * What the alarm asks about a photo. One method, so the ladder never learns whether the answer came from the phone
 * or from the Worker: [DawnLadder.onPhoto] takes a boolean and this is where the boolean is produced.
 */
interface DawnClassifier {
    /** Mean brightness 0..255 of the frame. The light gate reads this before anything is classified. */
    fun brightness(bitmap: Bitmap): Float

    /** The verdict for one frame. Never blocks on a network: whatever this returns, the alarm already knows it. */
    fun judge(bitmap: Bitmap): DawnVerdict

    /**
     * Does whatever this classifier needs before the first shot can be judged.
     *
     * The screen calls this the moment it opens, not when the shutter is pressed: the first shot at Fajr was paying
     * for the model load inside its own judge (main, 28 Dec 2026 - 582ms first, 240ms second on the harness), and a
     * person standing in the dark waiting for a shutter that looks live is the frozen screen this feature cannot be.
     */
    fun warmUp() {}
}

/**
 * EfficientNet-Lite0 int8, on the phone, on the exact file main measured (28 Dec 2026).
 *
 * The file is `assets/efficientnet_lite0_int8.tflite`, 5,434,517 bytes, sha256 pinned in [DawnAssetsTest] so a
 * different model cannot slip in and turn every morning into «مش متحقق». Its contract, from main:
 *
 *  - input `uint8 [1,224,224,3]`, no normalisation (the quant parameters do it);
 *  - output `uint8 [1,1000]`, `scale = 1/256`, `zeroPoint = 0`, so a class probability is `value / 256`;
 *  - class 741 `prayer rug`, class 896 `washbasin` (ImageNet's own indices; `labels.txt` has `background` on line 1
 *    so index i is line i+2).
 *
 * Two passes per shot - a centre crop and a letterbox of the whole frame - and the larger probability per class
 * wins. That is worth 3-9 points for 30-60ms, which is free on a shot that is already being taken.
 *
 * The runtime is LiteRT rather than tensorflow-lite on purpose: its `libLiteRt.so` is linked with `p_align = 0x4000`
 * (16 KB) on all three ABIs, so Play's «App must support 16 KB memory page sizes» rule cannot reject the update -
 * the same rule that already forced camera 1.4.2. Verified by reading the ELF program headers out of the AAR, the
 * same way the camera line was verified.
 */
class DawnOnDeviceClassifier(
    context: Context,
    private val assetName: String = MODEL_ASSET,
    private val inputSize: Int = INPUT_SIZE,
) : DawnClassifier, Closeable {

    private val appContext = context.applicationContext

    private val interpreterHolder = lazy {
        Interpreter(loadModel(), Interpreter.Options().apply { numThreads = 2 })
    }

    private val interpreter: Interpreter get() = interpreterHolder.value

    private fun loadModel(): ByteBuffer {
        val bytes = appContext.assets.open(assetName).use { it.readBytes() }
        // The interpreter needs a direct buffer it can read natively; the asset bytes are not one.
        return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply {
            put(bytes)
            rewind()
        }
    }

    override fun warmUp() {
        val started = android.os.SystemClock.elapsedRealtime()
        val already = interpreterHolder.isInitialized()
        interpreter
        android.util.Log.i(
            "RafeeqDawn",
            "model load ${android.os.SystemClock.elapsedRealtime() - started}ms warm=$already",
        )
    }

    override fun brightness(bitmap: Bitmap): Float {
        // A small copy is enough for a mean, and reading a full frame to average it would cost more than the model.
        val small = Bitmap.createScaledBitmap(bitmap, BRIGHTNESS_SIZE, BRIGHTNESS_SIZE, true)
        val pixels = IntArray(BRIGHTNESS_SIZE * BRIGHTNESS_SIZE)
        small.getPixels(pixels, 0, BRIGHTNESS_SIZE, 0, 0, BRIGHTNESS_SIZE, BRIGHTNESS_SIZE)
        if (small !== bitmap) small.recycle()
        return DawnPreprocess.meanBrightness(pixels)
    }

    override fun judge(bitmap: Bitmap): DawnVerdict {
        // Timed on purpose (main, 28 Dec 2026): whether a first inference is 120ms or 600ms decides whether this
        // reads as a camera or as a frozen screen, and only a phone can answer it. The line is one log entry per
        // attempt, so the screenshot harness can read the real number off logcat.
        val started = android.os.SystemClock.elapsedRealtime()
        val crop = run(cropPass(bitmap))
        val letterbox = run(letterboxPass(bitmap))

        val rug = DawnVerdictRule.best(crop[DawnThresholds.RUG_INDEX], letterbox[DawnThresholds.RUG_INDEX])
        val basin = DawnVerdictRule.best(crop[DawnThresholds.BASIN_INDEX], letterbox[DawnThresholds.BASIN_INDEX])
        val verdict = DawnVerdictRule.decide(rug = rug, basin = basin)
        android.util.Log.i(
            "RafeeqDawn",
            "judge ${android.os.SystemClock.elapsedRealtime() - started}ms rug=$rug basin=$basin verdict=$verdict",
        )
        return verdict
    }

    /** Pass one: the square in the middle of the frame, scaled to the model's input. */
    private fun cropPass(source: Bitmap): Bitmap {
        val box = DawnPreprocess.centerCrop(source.width, source.height)
        val cropped = Bitmap.createBitmap(source, box.left, box.top, box.width, box.height)
        val scaled = Bitmap.createScaledBitmap(cropped, inputSize, inputSize, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    /** Pass two: the whole frame, proportions kept, centred on a black square. */
    private fun letterboxPass(source: Bitmap): Bitmap {
        val canvas = Bitmap.createBitmap(inputSize, inputSize, Bitmap.Config.ARGB_8888)
        val draw = Canvas(canvas)
        draw.drawColor(Color.BLACK)
        val box = DawnPreprocess.letterbox(source.width, source.height, inputSize)
        val dst = RectF(
            box.left.toFloat(),
            box.top.toFloat(),
            (box.left + box.width).toFloat(),
            (box.top + box.height).toFloat(),
        )
        draw.drawBitmap(source, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        return canvas
    }

    /** One forward pass. The bitmap handed in is owned by this call and recycled. */
    private fun run(frame: Bitmap): FloatArray {
        val input = ByteBuffer.allocateDirect(1 * inputSize * inputSize * 3).order(ByteOrder.nativeOrder())
        val pixels = IntArray(inputSize * inputSize)
        frame.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
        frame.recycle()
        for (pixel in pixels) {
            input.put(((pixel shr 16) and 0xFF).toByte())
            input.put(((pixel shr 8) and 0xFF).toByte())
            input.put((pixel and 0xFF).toByte())
        }
        input.rewind()

        val output = Array(1) { ByteArray(CLASS_COUNT) }
        interpreter.run(input, output)

        val probabilities = FloatArray(CLASS_COUNT)
        for (i in 0 until CLASS_COUNT) {
            // uint8 output with scale 1/256 and zeroPoint 0: the probability is the unsigned byte over 256.
            probabilities[i] = (output[0][i].toInt() and 0xFF) / QUANT_SCALE_DIVISOR
        }
        return probabilities
    }

    override fun close() {
        if (interpreterHolder.isInitialized()) interpreterHolder.value.close()
    }

    companion object {
        const val MODEL_ASSET = "efficientnet_lite0_int8.tflite"
        const val INPUT_SIZE = 224
        const val CLASS_COUNT = 1000
        const val QUANT_SCALE_DIVISOR = 256f
        private const val BRIGHTNESS_SIZE = 64
    }
}
