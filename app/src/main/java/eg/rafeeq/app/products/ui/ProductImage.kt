package eg.rafeeq.app.products.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.products.Product
import eg.rafeeq.app.products.ProductImageLogic
import eg.rafeeq.app.products.ProductLogic
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.actionSoftText
import eg.rafeeq.app.ui.theme.cardBorder
import eg.rafeeq.app.ui.theme.isLightPalette
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.calmCard
import eg.rafeeq.app.ui.theme.calmCardAccent
import eg.rafeeq.app.ui.theme.dividerLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The brand's own mark, and nothing else (Muse, 21 Dec, answer 4: «لوجو رسمي أو حرف براند فقط»): the bundled mark
 * from the record's `logo`/`imageUrl` path when it carries one, otherwise the calm wash with the brand's first two
 * letters. Product photos are no longer tried — a row is the brand's identity, and one record's only "image" was
 * its own barcode. A code is never a letter source ([ProductImageLogic.brandInitials]).
 *
 * No image library ships in the app, so
 * this is a small loader: https only, sampled decode, memory cache, and a
 * failed or absent image simply stays the placeholder — never a broken-image
 * glyph. Only visible rows load (the directory is a LazyColumn).
 *
 * Light/white artwork on transparency (several brand marks) gets the dark
 * Nile tile instead of white, where it would vanish.
 */
@Composable
fun ProductImage(product: Product, size: Dp = 56.dp) {
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(RafeeqRadius.control)
    val assets = androidx.compose.ui.platform.LocalContext.current.assets
    val mark = product.brand?.let { bundledMarks[it] }
    val candidates = remember(product.gtin, product.imageUrl, mark) {
        ProductImageLogic.candidates(product.gtin, product.imageUrl, mark)
    }
    // Source + bitmap, so a cached fallback mark never blocks the product
    // photo: the effect below still tries every candidate above the one
    // already showing and swaps up when a better one loads.
    var loaded by remember(candidates) {
        mutableStateOf(
            candidates.firstNotNullOfOrNull { source ->
                ProductImageCache.get(source)?.let { source to it }
            }
        )
    }
    LaunchedEffect(candidates) {
        for (source in candidates) {
            if (source == loaded?.first) break
            val bitmap = withContext(Dispatchers.IO) { ProductImageCache.load(source, assets) }
            if (bitmap != null) {
                loaded = source to bitmap
                break
            }
        }
    }
    val bitmap = loaded?.second
    val darkTile = remember(bitmap) { bitmap?.let { ProductImageCache.needsDarkTile(it) } == true }
    Box(
        // No frame and no grey tile: the row already sits on a card, so a
        // bordered grey square around a 48dp photo read as an empty placeholder
        // rather than as the product (Muse, 2026-12-19, item 8). The image now
        // stands on the card's own surface; only a loaded dark logo keeps the
        // Nile tile it needs to be visible.
        Modifier.size(size).clip(shape).background(
            when {
                // A product with no photo keeps the same footprint as one with: the letter sits on a wash
                // instead of floating unframed, so the column does not change shape from row to row
                // (review, 20 Dec). In light the plain mintWash sat within a shade of the paper card, so
                // the tile read as empty page and the letters as the only thing there (P3 item 16): the
                // wash is deepened halfway to mint and the tile takes the card border, so it holds its
                // square in the column. Dark keeps the nile wash it already had.
                bitmap == null -> if (p.isLightPalette) p.mint.copy(alpha = 0.55f) else p.actionSoft
                darkTile -> p.nile
                else -> androidx.compose.ui.graphics.Color.White
            }
        ).then(
            if (bitmap == null) Modifier.border(1.dp, p.cardBorder, shape) else Modifier
        ),
        contentAlignment = Alignment.Center,
    ) {
        val shown = bitmap
        if (shown != null) {
            // A brand mark is drawn WHOLE, never cropped: the marks are wordmarks (Abu Auf, Juhayna) and Crop cut
            // the first letters off inside the square (screenshot on 0955cced: the tile read «auf»). A product
            // photo still fills the box - Fit left a wide photo as a thin band and the product read as missing
            // (review, 20 Dec).
            // The mark that is ACTUALLY drawn decides the scale: `product.imageUrl` is null for a row that carries a
            // bundled mark, so testing it kept every logo on Crop (main, 21 Dec).
            val brandMark = loaded?.first?.let(ProductImageLogic::isBrandMarkPath) == true
            Image(
                shown.asImageBitmap(), contentDescription = null,
                contentScale = if (brandMark) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (brandMark) Modifier.padding(size * 0.14f) else Modifier),
            )
        } else {
            Text(
                ProductImageLogic.brandInitials(product.brand, ProductLogic.displayName(product.name)),
                // ExtraBold is the drawn 800 face (Theme.kt maps Bold there too); naming it keeps
                // the fallback letters at the weight the tile was judged at, not a step lighter.
                fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.ExtraBold,
                color = p.actionSoftText,
            )
        }
    }
}

private object ProductImageCache {
    // ~48 sampled thumbnails; each is at most 512×512.
    private val cache = LruCache<String, Bitmap>(48)

    fun get(url: String): Bitmap? = cache.get(url)

    /** Sampled (at most ~64×64) so the decision costs nothing per row. */
    fun needsDarkTile(bitmap: Bitmap): Boolean {
        val stepX = maxOf(1, bitmap.width / 64)
        val stepY = maxOf(1, bitmap.height / 64)
        val pixels = ArrayList<Int>()
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                pixels.add(bitmap.getPixel(x, y))
                x += stepX
            }
            y += stepY
        }
        return ProductImageLogic.needsDarkBackground(pixels.toIntArray())
    }

    fun load(url: String, assets: android.content.res.AssetManager): Bitmap? {
        cache.get(url)?.let { return it }
        val bitmap = runCatching {
            if (ProductImageLogic.isBundledAssetPath(url)) {
                return@runCatching assets.open(url).use { decodeSampled(it.readBytes()) }
            }
            if (!url.startsWith("https://")) return@runCatching null
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = true
            }
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                val bytes = connection.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    while (true) {
                        val count = input.read(chunk)
                        if (count < 0) break
                        if (out.size() + count > 2 * 1024 * 1024) return@runCatching null
                        out.write(chunk, 0, count)
                    }
                    out.toByteArray()
                }
                decodeSampled(bytes)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
        if (bitmap != null) cache.put(url, bitmap)
        return bitmap
    }

    private fun decodeSampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}
