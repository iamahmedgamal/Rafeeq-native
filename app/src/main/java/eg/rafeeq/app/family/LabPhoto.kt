package eg.rafeeq.app.family

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * A lab report photo, the way the legacy keeps one (Family.jsx handleLabPhotoPick): the picked image is scaled
 * down to at most [MAX_WIDTH] wide, re-encoded as a [QUALITY] JPEG and stored as a data URL inside the record.
 * Nothing leaves the device, and the pick itself goes through the system photo picker, so the app still asks
 * for no permission of its own.
 */
object LabPhoto {
    const val MAX_WIDTH = 520
    const val QUALITY = 72

    /** Legacy's scale factor: never enlarge a small photo, and cap the width at [maxWidth]. */
    fun scale(width: Int, maxWidth: Int = MAX_WIDTH): Double =
        if (width <= 0) 1.0 else minOf(1.0, maxWidth.toDouble() / width)

    /** The pixel size legacy's canvas would end up with, rounded the way Math.round does. */
    fun targetSize(width: Int, height: Int, maxWidth: Int = MAX_WIDTH): Pair<Int, Int> {
        val s = scale(width, maxWidth)
        val w = (width * s).roundToInt().coerceAtLeast(1)
        val h = (height * s).roundToInt().coerceAtLeast(1)
        return w to h
    }

    /** Reads [uri] and returns the stored data URL, or null when it is not a readable image. */
    fun dataUrl(ctx: Context, uri: Uri): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // Decode a power-of-two downscale that is still at least as wide as the result, so a 12MP photo does not
        // sit in memory at full size just to be shrunk to 520px.
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_WIDTH) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null
        val (w, h) = targetSize(decoded.width, decoded.height)
        val scaled = if (decoded.width == w && decoded.height == h) decoded
        else Bitmap.createScaledBitmap(decoded, w, h, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
