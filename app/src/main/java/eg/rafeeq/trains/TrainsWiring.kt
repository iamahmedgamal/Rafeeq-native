package eg.rafeeq.trains

import eg.rafeeq.app.i18n.NotificationsChrome

import eg.rafeeq.app.i18n.TransitServicesChrome
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import eg.rafeeq.app.R
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.transit.TransportPriceStore
import eg.rafeeq.app.transit.bus.BusWiring
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * Wiring for the Trains module: the seams the app provides, the graph
 * that builds the repository once per process, and the Compose host that
 * mounts the trains tab. No DI framework — the same manual style as
 * MainActivity's AppServices construction.
 *
 * What lives here (and only here):
 * - [JsonTrainsCacheSerialiser]: [TrainsCacheSerialiser] over
 *   `org.json` (bundled on Android — no new dependency). A corrupt
 *   payload deserialises to null, which the repository already treats
 *   as "no cache", never as a wrong board.
 * - [NoFareBandRemoteSource]: the fare-band remote is the dashboard /
 *   Remote Config publish, which does not exist yet; until it does,
 *   `refreshAll()` is a no-op and fare cards read "غير متاحة حاليًا".
 * - [NoCrowdReportStore]: crowd reports need the Firestore collection
 *   + dashboard moderation workflow (TRAINS_PLAN.md §9); until then
 *   there are no confirmed reports, and submissions are refused.
 * - [SharedPrefsTripLogStore]: the on-device trip log the weekly summary reads,
 *   over the app's key/value store; trips are logged on follow and upserted on
 *   GPS arrival at the destination, so the summary finally has trips to report.
 * - [SystemTrainsNotifier]: [TrainsNotifier] over NotificationManager
 *   with the module's own channels.
 * - [TrainsGraph]: the process-wide singleton graph (Room database,
 *   repository, notifier). The workers and the tracking service get
 *   their repository/notifier from here through
 *   `defaultRepository` / `defaultNotifier` in TrainsAutomations.kt,
 *   which used to throw.
 * - [AlarmTrainReminderScheduler]: the exact-time reminder (AlarmManager
 *   via the app's shared AlarmPlan), with the WorkManager nudge kept as the
 *   reboot safety net — see TrainsAutomations.kt §2.
 * - [TrainsScreenHost]: mounts [TrainsScreen] with a [TrainsViewModel]
 *   built from the graph.
 *
 * NOT wired here: the periodic refresh / weekly summary workers are
 * only enqueued by `TrainsAutomations.scheduleAll()`, which MainActivity
 * calls on launch. The exact alarm is re-armed after a reboot by
 * `TrainsAutomations.rearmExactReminderAfterBoot()`, called from the app's
 * BootReceiver — the WorkManager nudge survives a reboot on its own.
 */

/** [TrainsCacheSerialiser] over org.json (framework, no new dependency). */
class JsonTrainsCacheSerialiser : TrainsCacheSerialiser {

    override fun serialiseDayBoard(board: DayBoard): String = JSONObject().apply {
        put("from", stationJson(board.from))
        put("to", stationJson(board.to))
        put("date", board.date.toString())
        put("onSale", JSONArray(board.onSale.map { trainJson(it) }))
        put("timetableOnly", JSONArray(board.timetableOnly.map { trainJson(it) }))
        put("skippedUnreconciled", board.skippedUnreconciled)
        put("readAt", board.readAt.toEpochMilli())
        put("timetableReadAt", board.timetableReadAt?.toEpochMilli() ?: JSONObject.NULL)
    }.toString()

    override fun deserialiseDayBoard(json: String): DayBoard? = runCatching {
        val o = JSONObject(json)
        DayBoard(
            from = station(o.getJSONObject("from")),
            to = station(o.getJSONObject("to")),
            date = LocalDate.parse(o.getString("date")),
            onSale = o.getJSONArray("onSale").toTrains(),
            timetableOnly = o.getJSONArray("timetableOnly").toTrains(),
            skippedUnreconciled = o.optInt("skippedUnreconciled"),
            readAt = Instant.ofEpochMilli(o.getLong("readAt")),
            timetableReadAt = o.optLong("timetableReadAt", -1)
                .takeIf { it >= 0 }?.let { Instant.ofEpochMilli(it) },
        )
    }.getOrNull()

    override fun serialiseTimetable(trips: List<TimetableTrip>): String =
        JSONArray(trips.map { tripJson(it) }).toString()

    override fun deserialiseTimetable(json: String): List<TimetableTrip> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).map { timetableTrip(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    override fun serialiseFareBandSet(set: FareBandSet): String = JSONObject().apply {
        put("network", set.network)
        put("bands", JSONArray(set.bands.map { bandJson(it) }))
        put("source", sourceJson(set.source))
        put("version", set.version)
    }.toString()

    override fun deserialiseFareBandSet(json: String): FareBandSet? = runCatching {
        val o = JSONObject(json)
        FareBandSet(
            network = o.getString("network"),
            bands = o.getJSONArray("bands").let { a ->
                (0 until a.length()).map { fareBand(a.getJSONObject(it)) }
            },
            source = source(o.getJSONObject("source")),
            version = o.optInt("version"),
        )
    }.getOrNull()

    // ── Station ──────────────────────────────────────────────────────────

    private fun stationJson(s: EnrStation): JSONObject = JSONObject().apply {
        put("ar", s.ar)
        put("en", s.en)
        put("id", s.id)
        put("code", s.code)
        put("hasVerifiedCoordinates", s.hasVerifiedCoordinates)
        put("latitude", s.latitude ?: JSONObject.NULL)
        put("longitude", s.longitude ?: JSONObject.NULL)
    }

    private fun station(o: JSONObject): EnrStation = EnrStation(
        ar = o.getString("ar"),
        en = o.getString("en"),
        id = o.getString("id"),
        code = o.getString("code"),
        hasVerifiedCoordinates = o.optBoolean("hasVerifiedCoordinates"),
        latitude = o.optDouble("latitude", Double.NaN).takeIf { !it.isNaN() },
        longitude = o.optDouble("longitude", Double.NaN).takeIf { !it.isNaN() },
    )

    // ── Train / stops / source ───────────────────────────────────────────

    private fun trainJson(t: Train): JSONObject = JSONObject().apply {
        put("number", t.number)
        put("typeAr", t.typeAr ?: JSONObject.NULL)
        put("from", stationJson(t.from))
        put("to", stationJson(t.to))
        put("date", t.date.toString())
        put("departIso", t.departIso)
        put("arriveIso", t.arriveIso)
        put("durationMin", t.durationMin)
        put("classes", JSONArray(t.classes.map { classJson(it) }))
        put("totalSeats", t.totalSeats)
        put("aggregateSeats", t.aggregateSeats ?: JSONObject.NULL)
        put("aggregateSoldOut", t.aggregateSoldOut)
        put("onSale", t.onSale)
        put("stops", JSONArray(t.stops.map { stopJson(it) }))
        put("source", sourceJson(t.source))
    }

    private fun train(o: JSONObject): Train = Train(
        number = o.getString("number"),
        typeAr = o.optString("typeAr").takeIf { it.isNotEmpty() },
        from = station(o.getJSONObject("from")),
        to = station(o.getJSONObject("to")),
        date = LocalDate.parse(o.getString("date")),
        departIso = o.getString("departIso"),
        arriveIso = o.getString("arriveIso"),
        durationMin = o.optInt("durationMin"),
        classes = o.getJSONArray("classes").let { a ->
            (0 until a.length()).map { trainClass(a.getJSONObject(it)) }
        },
        totalSeats = o.optInt("totalSeats"),
        aggregateSeats = if (o.isNull("aggregateSeats")) null else o.optInt("aggregateSeats", -1).takeIf { it >= 0 },
        aggregateSoldOut = o.optBoolean("aggregateSoldOut"),
        onSale = o.optBoolean("onSale"),
        stops = o.optJSONArray("stops")?.let { a ->
            (0 until a.length()).map { trainStop(a.getJSONObject(it)) }
        }.orEmpty(),
        source = source(o.getJSONObject("source")),
    )

    private fun JSONArray.toTrains(): List<Train> =
        (0 until length()).map { train(getJSONObject(it)) }

    private fun classJson(c: TrainClassAvailability): JSONObject = JSONObject().apply {
        put("code", c.code)
        put("seatsRemaining", c.seatsRemaining)
        put("fareEgp", c.fareEgp ?: JSONObject.NULL)
        put("soldOutFlag", c.soldOutFlag)
        // Both fields were dropped on the way to the cache (review item, 25 Dec): the Arabic label ENR published and
        // the per-coach seat counts came back null after a cache read, so a board read from the cache carried less
        // than the same board read live.
        put("sourceClassAr", c.sourceClassAr ?: JSONObject.NULL)
        put("coachAvailableSeats", c.coachAvailableSeats?.let { org.json.JSONArray(it) } ?: JSONObject.NULL)
    }

    private fun trainClass(o: JSONObject): TrainClassAvailability = TrainClassAvailability(
        code = o.getString("code"),
        seatsRemaining = o.optInt("seatsRemaining"),
        fareEgp = o.optDouble("fareEgp", Double.NaN).takeIf { !it.isNaN() },
        soldOutFlag = o.optBoolean("soldOutFlag", false),
        // An old cache has neither key, and both read back as absent rather than as an empty label or an empty list.
        // isNull, not optString's fallback (review, 25 Dec): org.json's optString answers the STRING "null" for a
        // JSONObject.NULL, so takeIf { isNotEmpty() } let it through and the class name printed as «null» on screen.
        sourceClassAr = if (o.isNull("sourceClassAr")) null else o.optString("sourceClassAr").takeIf { it.isNotEmpty() },
        coachAvailableSeats = o.optJSONArray("coachAvailableSeats")
            ?.let { a -> (0 until a.length()).map { a.optInt(it) } },
    )

    private fun stopJson(s: TrainStop): JSONObject = JSONObject().apply {
        put("stationId", s.stationId)
        put("station", s.station?.let { stationJson(it) } ?: JSONObject.NULL)
        put("orderIndex", s.orderIndex)
        put("arriveIso", s.arriveIso ?: JSONObject.NULL)
        put("departIso", s.departIso ?: JSONObject.NULL)
        put("distanceFromPreviousMetres", s.distanceFromPreviousMetres)
        put("standMin", s.standMin)
    }

    private fun trainStop(o: JSONObject): TrainStop = TrainStop(
        stationId = o.getString("stationId"),
        station = o.optJSONObject("station")?.let { station(it) },
        orderIndex = o.optInt("orderIndex"),
        arriveIso = o.optString("arriveIso").takeIf { it.isNotEmpty() },
        departIso = o.optString("departIso").takeIf { it.isNotEmpty() },
        distanceFromPreviousMetres = o.optInt("distanceFromPreviousMetres"),
        standMin = o.optInt("standMin"),
    )

    private fun sourceJson(s: SourceAttribution): JSONObject = JSONObject().apply {
        put("labelAr", s.labelAr)
        put("url", s.url ?: JSONObject.NULL)
        put("readAt", s.readAt.toEpochMilli())
        put("datasetCheckedAt", s.datasetCheckedAt ?: JSONObject.NULL)
    }

    private fun source(o: JSONObject): SourceAttribution = SourceAttribution(
        labelAr = o.getString("labelAr"),
        url = o.optString("url").takeIf { it.isNotEmpty() },
        readAt = Instant.ofEpochMilli(o.getLong("readAt")),
        datasetCheckedAt = o.optString("datasetCheckedAt").takeIf { it.isNotEmpty() },
    )

    // ── Timetable / fare bands ───────────────────────────────────────────

    private fun tripJson(t: TimetableTrip): JSONObject = JSONObject().apply {
        put("number", t.number)
        put("startIso", t.startIso)
        put("points", JSONArray(t.points.map { pointJson(it) }))
    }

    private fun timetableTrip(o: JSONObject): TimetableTrip = TimetableTrip(
        number = o.getString("number"),
        startIso = o.getString("startIso"),
        points = o.getJSONArray("points").let { a ->
            (0 until a.length()).map { timetablePoint(a.getJSONObject(it)) }
        },
    )

    private fun pointJson(p: TimetablePoint): JSONObject = JSONObject().apply {
        put("stationId", p.stationId)
        put("runMin", p.runMin)
        put("standMin", p.standMin)
        put("distanceFromPreviousMetres", p.distanceFromPreviousMetres)
    }

    private fun timetablePoint(o: JSONObject): TimetablePoint = TimetablePoint(
        stationId = o.getString("stationId"),
        runMin = o.optInt("runMin"),
        standMin = o.optInt("standMin"),
        distanceFromPreviousMetres = o.optInt("distanceFromPreviousMetres"),
    )

    private fun bandJson(b: FareBand): JSONObject = JSONObject().apply {
        put("maxStations", b.maxStations)
        put("priceEgp", b.priceEgp)
        put("ticketLabelAr", b.ticketLabelAr ?: JSONObject.NULL)
    }

    private fun fareBand(o: JSONObject): FareBand = FareBand(
        maxStations = o.optInt("maxStations"),
        priceEgp = o.optDouble("priceEgp"),
        ticketLabelAr = o.optString("ticketLabelAr").takeIf { it.isNotEmpty() },
    )
}

/**
 * Fare bands are published by the dashboard / Remote Config, which does
 * not exist yet — so there is nothing to pull. `refreshAll()` stays a
 * no-op and the fare section reads "غير متاحة حاليًا" until the
 * dashboard publishes the first set (values in TRAINS_PLAN.md §5).
 */
object NoFareBandRemoteSource : FareBandRemoteSource {
    override suspend fun fetchPublishedSets(): List<FareBandSet> = emptyList()
}

/**
 * Crowd reports need the Firestore collection + the dashboard
 * moderation workflow (TRAINS_PLAN.md §9): until they exist there are
 * no confirmed reports to show, and submissions are refused rather
 * than silently dropped. The trains screens have no submit UI yet, so
 * this path is currently unreachable from the UI.
 */
object NoCrowdReportStore : CrowdReportStore {
    override suspend fun confirmedFor(trainNumber: String, date: String): List<CrowdReport> =
        emptyList()

    override suspend fun unconfirmedCount(trainNumber: String, date: String): Int = 0

    override suspend fun submit(report: CrowdReport): ReportSubmitResult =
        ReportSubmitResult.SignInRequired

    override suspend fun confirm(reportId: String, uid: String): Boolean = false
    override suspend fun flag(reportId: String, uid: String, reason: String): Boolean = false
}

/** The on-device trip log: [SharedPrefsTripLogStore] over the app's key/value store. It used to be a no-op stub, so the weekly summary worker read an always-empty log and stayed silent; trips are now logged on follow (TrainsViewModel) and upserted on GPS arrival at the destination (TrainTrackingService). */
private fun tripLogStore(context: Context): TripLogStore =
    SharedPrefsTripLogStore(context.applicationContext)

/** [TrainsNotifier] over NotificationManager, with the module's own channels. */
class SystemTrainsNotifier(private val context: Context) : TrainsNotifier {
    private val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            listOf(
                Triple(CHANNEL_CHANGES, NotificationsChrome.trIn(context, "تغييرات القطارات"), NotificationManager.IMPORTANCE_DEFAULT),
                Triple(CHANNEL_REMINDERS, NotificationsChrome.trIn(context, "تذكير الرحلات"), NotificationManager.IMPORTANCE_DEFAULT),
                // Same channel the tracking service posts its ongoing notification to.
                Triple(TrainTrackingService.CHANNEL_TRIP, NotificationsChrome.trIn(context, "تتبّع الرحلة"), NotificationManager.IMPORTANCE_LOW),
            ).forEach { (id, name, importance) ->
                runCatching {
                    manager.createNotificationChannel(NotificationChannel(id, name, importance))
                }
            }
        }
    }

    override fun notifyRouteChanged(route: SavedRoute, changes: List<RouteChange>) {
        post(
            CHANNEL_CHANGES, "trains-changed:${route.from.id}|${route.to.id}".hashCode(),
            NotificationsChrome.trIn(context, "تغيّر في قطارك"),
            "${route.from.displayAr()} ← ${route.to.displayAr()}: " +
                (changes.firstOrNull()?.detailAr ?: TransitServicesChrome.tr("تغيّر في المواعيد أو الأسعار")),
        )
    }

    override fun notifyTripReminder(train: Train, minutesBefore: Long) {
        post(
            CHANNEL_REMINDERS, "trip-reminder:${train.number}:${train.date}".hashCode(),
            NotificationsChrome.trIn(context, "قطار {number} بعد {minutes} دقيقة", mapOf("number" to train.number, "minutes" to minutesBefore)),
            NotificationsChrome.trIn(
                context, "{from} ← {to} — جهّز نفسك للسفر.",
                mapOf("from" to train.from.displayAr(), "to" to train.to.displayAr()),
            ),
        )
    }

    override fun notifyWeeklySummary(summary: WeekTripSummary) {
        if (summary.tripCount == 0) return // never send an empty summary
        post(
            CHANNEL_REMINDERS, ID_WEEKLY,
            NotificationsChrome.trIn(context, "ملخص رحلات الأسبوع"),
            TrainNotifCopy.weeklySummaryBody(summary.tripCount, summary.mostUsedRouteAr),
        )
    }

    override fun notifyApproaching(stationNameAr: String, distanceMetres: Int, etaMin: Int?) {
        post(
            TrainTrackingService.CHANNEL_TRIP, ID_TRIP,
            TrainNotifCopy.approachingTitle(stationNameAr),
            TrainNotifCopy.approachingBody(distanceMetres, etaMin),
        )
    }

    override fun notifyArrived(stationNameAr: String) {
        post(TrainTrackingService.CHANNEL_TRIP, ID_TRIP, TrainNotifCopy.arrivedTitle(stationNameAr), TrainNotifCopy.ARRIVED_BODY)
    }

    override fun notifyTripEnded(destinationAr: String) {
        post(TrainTrackingService.CHANNEL_TRIP, ID_TRIP, TrainNotifCopy.tripEndedTitle(destinationAr), TrainNotifCopy.ARRIVED_BODY)
    }

    private fun post(channel: String, id: Int, title: String, body: String) {
        runCatching {
            manager.notify(
                id,
                NotificationCompat.Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_stat_rafeeq)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }

    companion object {
        const val CHANNEL_CHANGES = "trains-changes"
        const val CHANNEL_REMINDERS = "trains-reminders"
        const val ID_WEEKLY = 4202
        const val ID_TRIP = 4203
    }
}

/** The process-wide trains graph: one Room database, one repository, one notifier. */
object TrainsGraph {
    private val serialiser: TrainsCacheSerialiser = JsonTrainsCacheSerialiser()

    @Volatile private var database: TrainsDatabase? = null
    @Volatile private var fareBands: FareBandProvider? = null
    @Volatile private var repository: TrainsRepository? = null
    @Volatile private var notifier: TrainsNotifier? = null

    fun database(context: Context): TrainsDatabase =
        database ?: synchronized(this) {
            database ?: Room.databaseBuilder(
                context.applicationContext, TrainsDatabase::class.java, "trains.db",
            ).build().also { database = it }
        }

    fun fareBands(context: Context): FareBandProvider =
        fareBands ?: synchronized(this) {
            fareBands ?: RoomFareBandProvider(
                database(context), serialiser, NoFareBandRemoteSource,
            ).also { fareBands = it }
        }

    fun repository(context: Context): TrainsRepository =
        repository ?: synchronized(this) {
            repository ?: EnrTrainsRepository(
                EnrApi(), database(context), serialiser, fareBands(context), tripLogStore(context),
                SavedTrainRoutesStore(PrefsStore(context.applicationContext)),
            ).also { repository = it }
        }

    /** Exact-time trip reminders (AlarmManager via the shared AlarmPlan; WorkManager stays the fallback). */
    fun reminderScheduler(context: Context): TrainReminderScheduler =
        AlarmTrainReminderScheduler(context.applicationContext)

    fun notifier(context: Context): TrainsNotifier =
        notifier ?: synchronized(this) {
            notifier ?: SystemTrainsNotifier(context.applicationContext).also { notifier = it }
        }

    /** Sources-tab provider for Profile > «مصادر المعلومات». Wired into the Sources sheet (ProfileHost). Includes the live bus entries (BusSourcesProvider) alongside the trains ones. */
    fun sourcesProvider(context: Context): TrainsSourcesProvider =
        DefaultTrainsSourcesProvider(
            repository(context),
            fareBands(context),
            BusWiring.repository(context),
            TransportPriceStore.load(context),
        )
}

/** Mounts the live trains tab (replaces the old static TrainsTab in TransitScreen). */
@Composable
fun TrainsScreenHost(header: (@Composable () -> Unit)? = null, onBack: (() -> Unit)? = null, initialNumber: String = "") {
    val context = LocalContext.current
    val repository = remember(context) { TrainsGraph.repository(context) }
    val crowd = remember { NoCrowdReportStore }
    val vm: TrainsViewModel = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TrainsViewModel(repository, crowd) as T
        }
    })
    TrainsScreen(vm, onBack, initialNumber)
}
