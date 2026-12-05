package eg.rafeeq.app.schools

/**
 * Lane F data seams. The screen never talks to a network client directly: it asks a source, so tests
 * and renders run against [FakeSchoolsSource] and the shipped build gets whatever foundation wires.
 */
interface SchoolsSource {
    /** True when a directory request can be made at all (offline builds answer false). */
    fun online(): Boolean

    /** The directory endpoint. A failure here is state 6, not an empty list. */
    suspend fun loadDirectory(): Result<List<SchoolsLogic.School>>

    /** One school's full record for the card. A failure is state 14 and must not touch the list. */
    suspend fun loadSchool(id: String): Result<SchoolsLogic.School>
}

object NoSchoolsSource : SchoolsSource {
    override fun online(): Boolean = false
    override suspend fun loadDirectory(): Result<List<SchoolsLogic.School>> =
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

    override suspend fun loadDirectory(): Result<List<SchoolsLogic.School>> {
        directoryCalls++
        if (!online) return Result.failure(IllegalStateException("offline"))
        if (directoryFailuresLeft > 0) {
            directoryFailuresLeft--
            return Result.failure(IllegalStateException("directory failed"))
        }
        return Result.success(directory)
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
 * comment says the bundled rows are the source of truth so the free tier is not touched - so this source is always
 * "online" in the sense the screen asks about, and it answers from the asset on disk.
 */
class BundledSchoolsSource(private val readAsset: () -> String?) : SchoolsSource {

    private var cached: List<SchoolsLogic.School>? = null

    override fun online(): Boolean = true

    override suspend fun loadDirectory(): Result<List<SchoolsLogic.School>> = runCatching { rows() }

    override suspend fun loadSchool(id: String): Result<SchoolsLogic.School> = runCatching {
        rows().firstOrNull { it.id == id } ?: error("unknown school $id")
    }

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
                id = id,
                name = name,
                type = o["type"] as? String ?: "",
                area = o["area"] as? String ?: "",
                address = o["address"] as? String ?: "",
                fees = o["fees"] as? String ?: "",
                phone = o["phone"] as? String ?: "",
                gov = o["gov"] as? String ?: "",
                stages = (SchoolsJson.asArray(o["stages"]) ?: emptyList()).mapNotNull { it as? String },
                lat = (o["lat"] as? Number)?.toDouble(),
                lng = (o["lng"] as? Number)?.toDouble()
            )
        }
        if (parsed.isEmpty()) error("schools asset carried no rows")
        cached = parsed
        return parsed
    }
}
