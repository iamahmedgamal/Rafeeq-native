package eg.rafeeq.trains

/** Same train and departure can have a different seat count/stops for a different segment. */
internal fun trainJourneyKey(fromId: String, toId: String, day: String, number: String, departIso: String): String =
    listOf(fromId, toId, day, number, departIso).joinToString("|")

/** Main-thread route generation; a new search, invalid choice or route refresh invalidates earlier reads. */
internal class TrainJourneyReadGuard {
    private var generation = 0L
    fun snapshot(): Long = generation
    fun invalidate(): Long = ++generation
    fun accepts(token: Long): Boolean = token == generation
}
