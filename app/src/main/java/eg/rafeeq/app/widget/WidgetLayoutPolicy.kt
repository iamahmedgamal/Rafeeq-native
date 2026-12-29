package eg.rafeeq.app.widget

import kotlin.math.roundToInt

/** Physical content footprint, not the launcher's cell count. Kept pure for exact-size regression tests. */
internal data class WidgetBounds(val widthDp: Int, val heightDp: Int) {
    val short: Boolean get() = heightDp < 80
    val narrow: Boolean get() = widthDp < 250
    val tallCard: Boolean get() = heightDp >= 160
}

internal object WidgetLayoutPolicy {
    /** Full six-time grid at enlarged fonts only when the measured card has room for two rows. */
    // No upper bound (Claude, 27 Dec 2026): `heightDp < 250` made a 287x250 card drop the six times while a
    // 287x249 card kept them - one dp decided whether a taller card showed less, and the launcher hands us the
    // real measurement, not the designed 249. A taller card never has less room for the strip.
    fun prayerAccessibleGrid(bounds: WidgetBounds, fontScale: Float): Boolean =
        fontScale >= 1.3f && bounds.widthDp >= 280 && bounds.heightDp >= 220

    /** Compact 110–144dp or other non-grid short card at enlarged text. Preserve time with bounded hero. */
    fun prayerAccessibleCompact(bounds: WidgetBounds, fontScale: Float): Boolean =
        fontScale >= 1.5f && bounds.widthDp >= 250 && bounds.heightDp in 110..144

    /** A physically shallow stress footprint cannot reliably show both times at enlarged font.
     * The next prayer's clock time wins over the optional elapsed countdown. */
    fun prayerTimeOnly(bounds: WidgetBounds, fontScale: Float): Boolean =
        fontScale >= 1.5f && bounds.heightDp < 110

    /** The smallest card (under 250dp wide) at enlarged text: the countdown stands down so the
     *  prayer time stays on screen. The compact 250dp card keeps its own weighted hero and its
     *  countdown, so this never reaches it (Ahmed, 27 Dec: the time wins over the counter). */
    fun prayerSmallTimeOnly(bounds: WidgetBounds, fontScale: Float): Boolean =
        fontScale >= 1.3f && bounds.widthDp < 250

    /** The smallest card at enlarged text keeps the prayer, its time and the progress line.
     *  The Hijri date is the one line it can afford to lose. */
    fun prayerSmallDropsDate(bounds: WidgetBounds, fontScale: Float): Boolean =
        fontScale >= 1.3f && bounds.widthDp < 250 && bounds.heightDp <= 160

    /** The 250dp compact card at double text keeps the six times and the counter both: the
     *  Hijri/Gregorian line is the decoration that stands down so they fit. Main (29 Dec 2026):
     *  «متسقطش معلومة قبل ما تسقط ديكور» — the date is decoration, the counter is information. */
    fun prayerCompactKeepsTimes(bounds: WidgetBounds, fontScale: Float): Boolean =
        fontScale >= 1.8f && bounds.widthDp >= 250 && bounds.heightDp in 130..160

    /** The next prayer and its time are drawn once: in the strip when the strip shows, else in the capsule.
     * A large font hides the strip, so the capsule must carry the time there - the two are never both off. */
    fun prayerTimeInStripOnly(strip: Boolean, omitStrip: Boolean, largeText: Boolean, accessibleGrid: Boolean): Boolean =
        strip && !omitStrip && (!largeText || accessibleGrid)

    /** Tall headline stack is only safe at normal text scale; enlarged text takes wide horizontal layout. */
    fun expensesTall(bounds: WidgetBounds, fontScale: Float): Boolean =
        !bounds.narrow && bounds.heightDp >= 220 && fontScale < 1.3f

    fun valid(width: Int, height: Int): WidgetBounds? =
        WidgetBounds(width, height).takeIf { width in 60..600 && height in 40..600 }

    /** Legacy integers are documented dp. Some hosts instead return pixels: convert the WHOLE pair only
     * when it cannot fit the current screen or exceeds supported resize bounds. Never mix px and dp. */
    fun legacy(rawWidth: Int, rawHeight: Int, density: Float, screenWidthDp: Int, screenHeightDp: Int): WidgetBounds? {
        if (rawWidth <= 0 || rawHeight <= 0) return null
        val overBounds = rawWidth > 480 || rawHeight > 380 ||
            (screenWidthDp > 0 && rawWidth > screenWidthDp + 16) ||
            (screenHeightDp > 0 && rawHeight > screenHeightDp + 16)
        val scale = density.takeIf { it.isFinite() && it > 1f } ?: 1f
        val w = if (overBounds) (rawWidth / scale).roundToInt() else rawWidth
        val h = if (overBounds) (rawHeight / scale).roundToInt() else rawHeight
        return valid(w, h)?.takeIf { w <= 480 && h <= 380 }
    }

    /** A host sometimes copies all four resize limits, not the placed orientation pair. */
    fun resizeBoundsOnly(minW: Int, maxW: Int, minH: Int, maxH: Int, density: Float): Boolean {
        fun matches(scale: Float): Boolean {
            val reported = listOf(minW, maxW, minH, maxH).map { (it / scale).roundToInt() }
            return reported == listOf(110, 480, 60, 380) || reported == listOf(146, 420, 60, 220)
        }
        return matches(1f) || (density.isFinite() && density > 1f && matches(density))
    }
}
