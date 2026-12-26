package eg.rafeeq.app.mushaf

/** A completed failure is not a pending decode and must never show a held page. */
internal data class PageDecodeResult<T>(val value: T?, val complete: Boolean) {
    val failed: Boolean get() = complete && value == null
    fun visibleWhilePending(held: T?): T? = value ?: if (complete) null else held
}
