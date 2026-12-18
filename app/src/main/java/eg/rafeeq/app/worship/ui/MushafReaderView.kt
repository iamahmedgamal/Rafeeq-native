package eg.rafeeq.app.worship.ui

/**
 * What the page area draws, as a rule a test can hold. The text is the page when the raster is not on the
 * device or when «آيات الصفحة» asks for it (Worship.jsx:972); the raster is the page otherwise; and a page
 * that is on neither the device nor the network gets the not-downloaded card, which says so and offers
 * «إعادة المحاولة» - never an empty sheet.
 */
object MushafReaderView {
    fun showsText(hasText: Boolean, hasImage: Boolean, textMode: Boolean): Boolean =
        hasText && (textMode || !hasImage)

    fun showsNotDownloaded(hasText: Boolean, hasImage: Boolean): Boolean = !hasText && !hasImage
}
