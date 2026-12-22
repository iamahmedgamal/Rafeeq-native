package eg.rafeeq.app.transit

import java.security.MessageDigest

/**
 * The gate a transport-price snapshot passes before this device shows it, and the key that names it on disk.
 *
 * Why a gate at all: the panel's promise is that a price is never printed without the day it covers
 * ([RoutePrice] refuses a row with no dates, and the title reads the day from the index). A snapshot that arrives
 * over the network is the one input that can break that promise — a half-written index, a chunk from another
 * travel day, a file name that walks out of the cache directory, a set whose own total disagrees with its origins.
 * Every such copy is refused here; the caller then keeps the last good snapshot it installed, or the copy inside
 * the APK.
 *
 * Pure: no Android types, so each rule runs on the JVM against the shipped snapshot and against the shapes a
 * broken publish produces.
 */
object TransportPriceBatch {

    /**
     * The site publishes the index under this name — `transport-prices` with a hyphen, and the chunks under the
     * camel-case `transportPrices/` folder. Both were read live on 2026-12-19: the index answers 34,579 bytes and
     * `transportPrices/train/train-01.json` 348,410 bytes; the camel-case index and the hyphenated chunk folder
     * are both 404, so the two names are not interchangeable.
     */
    const val INDEX_PATH = "/data/transport-prices.index.json"

    fun chunkPath(mode: String, file: String): String = "/data/transportPrices/$mode/$file"

    /** A phone on a slow network must not sit on an empty screen, and a wrong URL must not be swallowed whole. */
    const val MAX_BYTES = 5 * 1024 * 1024

    private val DAY = Regex("\\d{4}-\\d{2}-\\d{2}")

    /**
     * A file name from a published index becomes a path on this device and a segment of a request URL, so it is
     * exactly the shape the snapshot's own names have: no slash, no dot-dot, no query, no leading dot.
     */
    private val FILE = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
    private val SHA = Regex("[a-f0-9]{64}")
    private val KEY = Regex("[a-f0-9]{16}")

    /** An ISO travel/read day, and a day the calendar actually has (2026-02-31 is not a date). */
    fun isDay(value: String): Boolean =
        DAY.matches(value) && runCatching { java.time.LocalDate.parse(value) }.isSuccess

    /**
     * A day, or a full ISO instant. Newer publishes stamp a set's read clock where an older one carried a plain
     * date ("2026-12-20T03:03:39.399Z" on 20 December 2026), and the gate refused the whole index for it — the
     * app's own date line was already printing the day out of that string (DateFormat.dmy reads the date part).
     */
    fun isStamp(value: String): Boolean =
        isDay(value) || (STAMP.matches(value) && isDay(value.take(10)))

    private val STAMP = Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2}(\\.\\d+)?)?(Z|[+-]\\d{2}:\\d{2})?")

    fun isFileName(value: String): Boolean = FILE.matches(value)

    fun isSha(value: String): Boolean = SHA.matches(value)

    /** A snapshot key is the first 16 hex of its index's digest: safe as a directory name, and it names the bytes. */
    fun isKey(value: String): Boolean = KEY.matches(value)

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** The key a snapshot's index text installs under. Two different indexes never share a directory. */
    fun key(indexText: String): String = sha256Hex(indexText.toByteArray(Charsets.UTF_8)).take(16)

    /**
     * The index text as the panel reads it, or null when it is not that shape. The size check comes first: an
     * HTML error page dressed up as JSON, or a truncated body, is refused before any parser sees it.
     */
    fun parseIndex(text: String, today: String? = null): TransportPrices.Index? {
        if (text.isBlank() || text.length > MAX_BYTES) return null
        return TransportPrices.index(MiniJson.parse(text), today)
    }

    /**
     * The date line every screen reads. Both kinds must be dated — a trains panel titled «ليوم» with no day is
     * exactly the state this gate exists to keep off a screen — and every bus set must agree with its own key, or
     * the picker would offer a day whose rows were read for another one.
     */
    fun dated(index: TransportPrices.Index): Boolean {
        for (kind in listOf("bus", "train")) {
            val dates = index.datesFor(kind)
            if (!isDay(dates.travelDate) || !isStamp(dates.fetchedAt)) return false
            if (dates.fetchedFrom.isNotEmpty() && !isStamp(dates.fetchedFrom)) return false
            if (dates.fetchedTo.isNotEmpty() && !isStamp(dates.fetchedTo)) return false
        }
        if (index.trains.isEmpty() || !countable(index.trains)) return false
        // `total` is the publisher's field and it carried two meanings: trains spent it on the one day the flat list
        // held, buses on every carried day. The publisher is unifying it; until then this file must not refuse a
        // published index for either reading, so with dated sets the per-set row sums are the check, and `total` is
        // only used in the legacy shape where it is the flat list's own sum.
        if (index.trainSets.isNotEmpty()) {
            if (!index.trainSets.all { set ->
                    set.rows > 0 && countable(set.files) &&
                        set.files.fold(0L) { acc, f -> acc + f.rows } == set.rows.toLong()
                }
            ) return false
        } else if (index.trainsTotal > 0 && index.trains.fold(0L) { acc, o -> acc + o.rows } != index.trainsTotal.toLong()) {
            return false
        }
        if (index.busSets.isNotEmpty()) {
            if (!index.busSets.all { it.date == it.travelDate && isDay(it.date) }) return false
            if (!index.busSets.all { counted(it.total, it.origins) }) return false
            // The top-level total is the check that catches a publish that lost a whole set, not just rows.
            val setsTotal = index.busSets.fold(0L) { acc, set -> acc + set.total }
            return index.busesTotal <= 0 || setsTotal == index.busesTotal.toLong()
        }
        // A legacy single-set index carries no per-set total, so its origins only have to be countable.
        if (index.buses.isEmpty() || !countable(index.buses)) return false
        val busRows = index.buses.fold(0L) { acc, o -> acc + o.rows }
        return index.busesTotal <= 0 || busRows == index.busesTotal.toLong()
    }

    /** A set is countable when its declared total is the sum of its origins, and no file name repeats or escapes. */
    private fun counted(total: Int, origins: List<TransportPrices.Origin>): Boolean =
        total > 0 && origins.isNotEmpty() && origins.fold(0L) { acc, o -> acc + o.rows } == total.toLong() &&
            countable(origins)

    private fun countable(origins: List<TransportPrices.Origin>): Boolean =
        origins.all { isFileName(it.file) && it.rows > 0 && (it.sha256.isEmpty() || isSha(it.sha256)) } &&
            origins.distinctBy { it.file }.size == origins.size

    /**
     * One chunk, against the index that named it. Three things have to hold: the row count is the one the index
     * promises (a chunk from another day, or a truncated download, fails here), no row is dated by a different
     * travel day than its set (the row-level date line the panel prints), and at least one row attests that day —
     * a file whose rows carry no dates at all cannot prove which day it belongs to.
     */
    fun chunkOk(dates: TransportPrices.Dates, origin: TransportPrices.Origin, rows: List<JMap>?): Boolean {
        if (rows == null) return false
        if (origin.rows <= 0 || rows.size != origin.rows) return false
        var attested = 0
        for (row in rows) {
            val travel = T.strOr(row["priceTravelDate"]).trim()
            if (travel.isEmpty()) continue
            if (travel != dates.travelDate) return false
            attested++
        }
        return attested > 0
    }

    /** A chunk that publishes a digest must match it byte for byte; no digest means the count check decides. */
    fun shaOk(origin: TransportPrices.Origin, bytes: ByteArray): Boolean =
        origin.sha256.isEmpty() || sha256Hex(bytes).equals(origin.sha256, ignoreCase = true)

    /** Which set a chunk belongs to: a bus file can sit in any bus day, a train file in the one train set. */
    fun originFor(index: TransportPrices.Index, mode: String, file: String): Pair<TransportPrices.Origin, TransportPrices.Dates>? {
        if (!isFileName(file)) return null
        if (mode == "train") {
            // A train file can sit in the flat list (the newest published day) or in a dated set, and the panel now
            // lists the dated set for the day it shows. Resolve it wherever it lives, and hand back that set's own
            // dates — a chunk is only ever proved against the day its own files were published for.
            index.trainSets.firstOrNull { set -> set.files.any { it.file == file } }?.let { set ->
                val origin = set.files.first { it.file == file }
                return origin to TransportPrices.Dates(set.travelDate, set.fetchedAt, set.fetchedFrom, set.fetchedTo)
            }
            val origin = index.trains.firstOrNull { it.file == file } ?: return null
            return origin to index.datesFor("train")
        }
        index.busSets.firstOrNull { set -> set.origins.any { it.file == file } }?.let { set ->
            val origin = set.origins.first { it.file == file }
            return origin to TransportPrices.Dates(set.travelDate, set.fetchedAt, set.fetchedFrom, set.fetchedTo)
        }
        // The legacy single-set index has one bus set and no per-day key.
        val origin = index.buses.firstOrNull { it.file == file } ?: return null
        return origin to index.datesFor("bus")
    }

    /** One small chunk of a batch, with the set it belongs to: what a refresh proves before adopting the batch. */
    data class Probe(val mode: String, val origin: TransportPrices.Origin, val dates: TransportPrices.Dates)

    /**
     * The smallest chunk in a new batch, fetched before the batch is adopted. A publish whose index and chunks
     * disagree is caught here, on one small file, instead of on the origin a person happened to open.
     */
    fun probeOrigin(index: TransportPrices.Index): Probe? {
        val all = buildList {
            index.trains.forEach { add(Probe("train", it, index.datesFor("train"))) }
            if (index.busSets.isNotEmpty()) {
                index.busSets.forEach { set ->
                    val dates = TransportPrices.Dates(set.travelDate, set.fetchedAt, set.fetchedFrom, set.fetchedTo)
                    set.origins.forEach { add(Probe("bus", it, dates)) }
                }
            } else {
                index.buses.forEach { add(Probe("bus", it, index.datesFor("bus"))) }
            }
        }
        return all.filter { it.origin.rows > 0 && isFileName(it.origin.file) }.minByOrNull { it.origin.rows }
    }
}
