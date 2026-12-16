package eg.rafeeq.app.schools

import eg.rafeeq.app.core.ArabicDigits.latinDigits

/**
 * Lane F data seams. The screen never talks to a network client directly: it asks a source, so tests
 * and renders run against [FakeSchoolsSource] and the shipped build gets whatever foundation wires.
 */
interface SchoolsSource {
    /** True when a directory request can be made at all (offline builds answer false). */
    fun online(): Boolean

    /**
     * The directory endpoint. A failure here is state 6, not an empty list. [cursor] is the last row already
     * loaded; the next page is what comes after it, and null asks for the first page.
     */
    suspend fun loadDirectory(cursor: String? = null): Result<List<SchoolsLogic.School>>

    /** One school's full record for the card. A failure is state 14 and must not touch the list. */
    suspend fun loadSchool(id: String): Result<SchoolsLogic.School>
}

object NoSchoolsSource : SchoolsSource {
    override fun online(): Boolean = false
    override suspend fun loadDirectory(cursor: String?): Result<List<SchoolsLogic.School>> =
        Result.failure(IllegalStateException("no schools source"))
    override suspend fun loadSchool(id: String): Result<SchoolsLogic.School> =
        Result.failure(IllegalStateException("no schools source"))
}

/** Test/render source. Mutable so a test can make the next call fail. */
class FakeSchoolsSource(
    private var directory: List<SchoolsLogic.School> = emptyList(),
    private var cards: Map<String, SchoolsLogic.School> = emptyMap(),
    private var online: Boolean = true
) : SchoolsSource {

    var directoryFailuresLeft: Int = 0
    var cardFailuresLeft: Int = 0
    var directoryCalls: Int = 0
    var cardCalls: Int = 0
        private set

    fun setDirectory(rows: List<SchoolsLogic.School>) { directory = rows }
    fun setCard(row: SchoolsLogic.School) { cards = cards + (row.id to row) }
    fun setOnline(value: Boolean) { online = value }

    override fun online(): Boolean = online

    /** When set, the fake serves pages of this size and records the cursor each call carried. */
    var pageSize: Int? = null
    val cursors: MutableList<String?> = mutableListOf()

    override suspend fun loadDirectory(cursor: String?): Result<List<SchoolsLogic.School>> {
        directoryCalls++
        cursors += cursor
        if (!online) return Result.failure(IllegalStateException("offline"))
        if (directoryFailuresLeft > 0) {
            directoryFailuresLeft--
            return Result.failure(IllegalStateException("directory failed"))
        }
        val size = pageSize ?: return Result.success(directory)
        val start = if (cursor == null) 0 else directory.indexOfFirst { it.id == cursor } + 1
        if (start < 0 || start >= directory.size) return Result.success(emptyList())
        return Result.success(directory.subList(start, minOf(start + size, directory.size)))
    }

    override suspend fun loadSchool(id: String): Result<SchoolsLogic.School> {
        cardCalls++
        if (!online) return Result.failure(IllegalStateException("offline"))
        if (cardFailuresLeft > 0) {
            cardFailuresLeft--
            return Result.failure(IllegalStateException("card failed"))
        }
        val row = cards[id] ?: directory.firstOrNull { it.id == id }
        return if (row == null) Result.failure(IllegalStateException("unknown school")) else Result.success(row)
    }
}

/**
 * The directory the app ships with: the same bundled data the legacy reads (src/data/schools.js plus its
 * egyptschools.info chunk, 954 rows at 2.10.53). The legacy never fetches the directory over the network - its own
 * comment says the bundled rows are the source of truth so the free tier is not touched - so this source answers
 * from the asset on disk and needs no connection.
 */
class BundledSchoolsSource(private val readAsset: () -> String?) : SchoolsSource {

    private var cached: List<SchoolsLogic.School>? = null

    override fun online(): Boolean = true

    /** The asset is the whole directory, so the first page is everything and there is never a next page. */
    // 781KB asset parse off the caller's (main) dispatcher, like offices.
    override suspend fun loadDirectory(cursor: String?): Result<List<SchoolsLogic.School>> = try {
        val all = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { rows() }
        Result.success(if (cursor == null) all else emptyList())
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
      catch (e: Exception) { Result.failure(e) }

    override suspend fun loadSchool(id: String): Result<SchoolsLogic.School> = try {
        Result.success(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            rows().firstOrNull { it.id == id } ?: error("unknown school " + id)
        })
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
      catch (e: Exception) { Result.failure(e) }

    private fun rows(): List<SchoolsLogic.School> {
        cached?.let { return it }
        val text = readAsset() ?: error("schools asset is missing")
        val root = SchoolsJson.asObject(SchoolsJson.parse(text)) ?: error("schools asset is not an object")
        val list = SchoolsJson.asArray(root["rows"]) ?: emptyList()
        val parsed = list.mapNotNull { item ->
            val o = SchoolsJson.asObject(item) ?: return@mapNotNull null
            val id = o["id"] as? String ?: return@mapNotNull null
            val name = o["name"] as? String ?: return@mapNotNull null
            if (name.isBlank()) return@mapNotNull null
            SchoolsLogic.School(
                id = id, name = latinDigits(name),
                type = latinDigits(o["type"] as? String ?: ""), area = latinDigits(o["area"] as? String ?: ""),
                address = latinDigits(o["address"] as? String ?: ""), fees = latinDigits(o["fees"] as? String ?: ""),
                phone = latinDigits(o["phone"] as? String ?: ""), gov = latinDigits(o["gov"] as? String ?: ""),
                stages = (SchoolsJson.asArray(o["stages"]) ?: emptyList()).mapNotNull { (it as? String)?.let(::latinDigits) },
                lat = (o["lat"] as? Number)?.toDouble(), lng = (o["lng"] as? Number)?.toDouble()
            )
        }
        if (parsed.isEmpty()) error("schools asset carried no rows")
        cached = parsed
        return parsed
    }
}
