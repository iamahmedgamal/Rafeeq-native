package eg.rafeeq.trains

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Instant
import java.time.LocalDate

/**
 * Offline cache (Room). The trains tab must work in the metro (no signal):
 * stations, the last good day board, the last timetable and the fare bands are
 * cached; a cached board is shown ONLY with a date-free "نسخة محفوظة" chip on
 * the trains screen, while its full read date lives in the Sources tab.
 *
 * Cache policy (mirrors the React tree):
 * - Day board: network-first, cached per (from, to, date). A cached board is
 *   shown only when the network fails; it is never presented as fresh.
 * - Timetable: one row per date, kept until the date passes, then pruned.
 * - Station list: refreshed from the API when the app starts a trains session
 *   and the cached copy is older than 7 days; the bundled 39-station seed
 *   ([EnrStations.ALL]) is the fallback when nothing was ever fetched.
 * - Fare bands: NEVER seeded from the bundle. A band set arrives only from the
 *   dashboard / Remote Config / Firestore and is cached with its source + date.
 *   No cached set = fare section shows "غير متاحة حاليًا".
 * - Crowd reports: cached locally until moderated; a report the user sent is
 *   never shown as fact until its status becomes CONFIRMED.
 *
 * Requires Room in the app module (`androidx.room:room-runtime`, `room-ktx`).
 * If the native app already has a Room database, merge these entities/DAOs into
 * it instead of creating a second database — [TrainsDatabase] exists only so
 * this module compiles standalone.
 */

// ── Entities ────────────────────────────────────────────────────────────────

@Entity(tableName = "train_day_boards")
data class CachedDayBoard(
    @PrimaryKey val key: String,               // "$fromId|$toId|$date"
    val fromId: String,
    val toId: String,
    val date: String,                          // yyyy-MM-dd
    val payloadJson: String,                   // DayBoard serialised (see TrainsCacheSerialiser)
    val readAtEpochMs: Long,
    val timetableReadAtEpochMs: Long?,
)

@Entity(tableName = "train_timetables")
data class CachedTimetable(
    @PrimaryKey val date: String,              // yyyy-MM-dd (the `to` of the window)
    val payloadJson: String,                   // List<TimetableTrip> serialised
    val readAtEpochMs: Long,
)

@Entity(tableName = "enr_stations_cache")
data class CachedStation(
    @PrimaryKey val id: String,
    val ar: String,
    val en: String,
    val code: String,
    val hasVerifiedCoordinates: Boolean,
    val latitude: Double?,
    val longitude: Double?,
)

@Entity(tableName = "fare_band_sets")
data class CachedFareBandSet(
    @PrimaryKey val network: String,           // "metro" | "lrt" | "brt"
    val payloadJson: String,                   // FareBandSet serialised
    val version: Int,
    val sourceUrl: String?,
    val sourceReadAtEpochMs: Long,
    val datasetCheckedAt: String?,
)

@Entity(tableName = "crowd_reports")
data class CachedCrowdReport(
    @PrimaryKey val id: String,
    val trainNumber: String,
    val date: String,
    val fromId: String,
    val toId: String,
    val kind: String,                          // "crowding" | "seats" | "delay" | "correction"
    val value: String,                         // e.g. "crowded" / "seats_available" / free text (<= 500 chars)
    val status: String,                        // "unconfirmed" | "confirmed" | "rejected"
    val createdByUid: String,
    val createdAtEpochMs: Long,
    val confirmCount: Int = 0,
    val reportCount: Int = 0,
)

// ── DAOs ────────────────────────────────────────────────────────────────────

@Dao
interface DayBoardDao {
    @Query("SELECT * FROM train_day_boards WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): CachedDayBoard?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(board: CachedDayBoard)

    @Query("DELETE FROM train_day_boards WHERE date < :today")
    suspend fun pruneBefore(today: String)
}

@Dao
interface TimetableDao {
    @Query("SELECT * FROM train_timetables WHERE date = :date LIMIT 1")
    suspend fun get(date: String): CachedTimetable?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: CachedTimetable)

    @Query("DELETE FROM train_timetables WHERE date < :today")
    suspend fun pruneBefore(today: String)
}

@Dao
interface StationDao {
    @Query("SELECT * FROM enr_stations_cache")
    suspend fun getAll(): List<CachedStation>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(stations: List<CachedStation>)
}

@Dao
interface FareBandDao {
    @Query("SELECT * FROM fare_band_sets WHERE network = :network LIMIT 1")
    suspend fun get(network: String): CachedFareBandSet?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(set: CachedFareBandSet)
}

@Dao
interface CrowdReportDao {
    @Query("SELECT * FROM crowd_reports WHERE trainNumber = :trainNumber AND date = :date AND status = 'confirmed' ORDER BY createdAtEpochMs DESC")
    suspend fun confirmedFor(trainNumber: String, date: String): List<CachedCrowdReport>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(report: CachedCrowdReport)
}

// ── Database ────────────────────────────────────────────────────────────────

class Converters {
    @TypeConverter fun fromInstant(v: Long?): Instant? = v?.let { Instant.ofEpochMilli(it) }
    @TypeConverter fun toInstant(v: Instant?): Long? = v?.toEpochMilli()
    @TypeConverter fun fromDate(v: String?): LocalDate? = v?.let { LocalDate.parse(it) }
    @TypeConverter fun toDate(v: LocalDate?): String? = v?.toString()
}

@Database(
    entities = [CachedDayBoard::class, CachedTimetable::class, CachedStation::class,
        CachedFareBandSet::class, CachedCrowdReport::class],
    version = 1, exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class TrainsDatabase : RoomDatabase() {
    abstract fun dayBoardDao(): DayBoardDao
    abstract fun timetableDao(): TimetableDao
    abstract fun stationDao(): StationDao
    abstract fun fareBandDao(): FareBandDao
    abstract fun crowdReportDao(): CrowdReportDao
}

/**
 * Serialisation seam. The repository stores DayBoard / TimetableTrip / FareBandSet
 * as JSON strings so the cache does not depend on the network DTOs. Implement with
 * kotlinx-serialization or Moshi — whichever the native app already uses — behind
 * this interface; do NOT hand-roll a second JSON parser (org.json is used only
 * for the ENR API responses in EnrApi.kt).
 */
interface TrainsCacheSerialiser {
    fun serialiseDayBoard(board: DayBoard): String
    fun deserialiseDayBoard(json: String): DayBoard?
    fun serialiseTimetable(trips: List<TimetableTrip>): String
    fun deserialiseTimetable(json: String): List<TimetableTrip>
    fun serialiseFareBandSet(set: FareBandSet): String
    fun deserialiseFareBandSet(json: String): FareBandSet?
}
