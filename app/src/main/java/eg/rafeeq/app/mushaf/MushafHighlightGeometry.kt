package eg.rafeeq.app.mushaf

import androidx.compose.ui.geometry.Rect

/**
 * Where the page image is actually drawn inside its layout box, before any zoom.
 *
 * The page is drawn with ContentScale.Fit inside a box that is not the image's own ratio, so the drawn sheet is
 * centred with a margin on one axis. [fitTapToBitmapPx] already maps a finger the other way; this is the same
 * arithmetic kept in one place so the highlight layer and the hit test can never disagree (Claude's review, item 6).
 */
internal data class PagePlacement(val left: Float, val top: Float, val scale: Float)

/** The image's ayahinfo coordinate space: x in [23,1256], y in [28,2031] (see MushafAyahinfo's class doc). */
internal const val AYAHINFO_IMAGE_WIDTH = 1280
internal const val AYAHINFO_IMAGE_HEIGHT = 2071

internal fun pagePlacement(
    layoutWidth: Int,
    layoutHeight: Int,
    bitmapWidth: Int,
    bitmapHeight: Int,
): PagePlacement? {
    if (layoutWidth <= 0 || layoutHeight <= 0) return null
    if (bitmapWidth <= 0 || bitmapHeight <= 0) return null
    val scale = minOf(
        layoutWidth.toFloat() / bitmapWidth,
        layoutHeight.toFloat() / bitmapHeight,
    )
    val drawnWidth = bitmapWidth * scale
    val drawnHeight = bitmapHeight * scale
    return PagePlacement(
        left = (layoutWidth - drawnWidth) / 2f,
        top = (layoutHeight - drawnHeight) / 2f,
        scale = scale,
    )
}

/**
 * The screen rectangle of one line of one ayah, after the fit and after the zoom the image is drawn at.
 *
 * The image carries `graphicsLayer { translationX = pageDrag + panX; translationY = panY; scaleX = scaleY = zoom }`,
 * whose default transform origin is the layer's centre - so a point moves about the centre by [zoom] and then by the
 * pan, in that order. Drawing through this function and putting the layer inside the same graphicsLayer keeps the
 * boxes on the verse at every zoom; drawing outside it would leave them behind the moment a finger pinches.
 *
 * Returns null when the box carries no vertical extent: a rectangle with no height is not a highlight, and guessing
 * one would paint a band across the wrong line.
 */
internal fun highlightRectOnScreen(
    box: MushafAyahinfo.AyahHighlight.LineBox,
    placement: PagePlacement,
    layoutWidth: Int,
    layoutHeight: Int,
    zoom: Float,
    panX: Float,
    panY: Float,
): Rect? {
    if (box.bottom <= box.top) return null
    if (box.right <= box.left) return null
    val cx = layoutWidth / 2f
    val cy = layoutHeight / 2f
    fun screenX(imageX: Float): Float {
        val fitted = placement.left + imageX * placement.scale
        return cx + (fitted - cx) * zoom + panX
    }
    fun screenY(imageY: Float): Float {
        val fitted = placement.top + imageY * placement.scale
        return cy + (fitted - cy) * zoom + panY
    }
    return Rect(
        left = screenX(box.left),
        top = screenY(box.top),
        right = screenX(box.right),
        bottom = screenY(box.bottom),
    )
}

/**
 * True when the drawn page is the untrimmed sheet the ayahinfo coordinates were measured on.
 *
 * Page 1 is trimmed to its printed ink before it is drawn ([trimToInk]); its pixels are then not the sheet's pixels,
 * so every box would land offset by the trim. The highlight layer stays off on such a page instead of drawing a
 * rectangle that is nearly right.
 */
internal fun highlightSpaceMatches(bitmapWidth: Int, bitmapHeight: Int): Boolean =
    bitmapWidth == AYAHINFO_IMAGE_WIDTH && bitmapHeight == AYAHINFO_IMAGE_HEIGHT

/** Map a line in the original archive sheet to the visible, cropped bitmap. No guessed coordinates. */
internal fun cropAyahinfoLineBox(
    box: MushafAyahinfo.AyahHighlight.LineBox,
    cropLeft: Int,
    cropTop: Int,
    width: Int,
    height: Int,
): MushafAyahinfo.AyahHighlight.LineBox? {
    if (width <= 0 || height <= 0) return null
    val l = (box.left - cropLeft).coerceIn(0f, width.toFloat())
    val r = (box.right - cropLeft).coerceIn(0f, width.toFloat())
    val t = (box.top - cropTop).coerceIn(0f, height.toFloat())
    val b = (box.bottom - cropTop).coerceIn(0f, height.toFloat())
    if (r <= l || b <= t) return null
    return box.copy(left = l, right = r, top = t, bottom = b)
}
