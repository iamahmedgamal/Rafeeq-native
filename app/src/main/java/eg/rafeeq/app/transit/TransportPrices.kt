package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.TransitServicesChrome

/**
 * Port of components/TransportPrices.jsx: the dated "starting price" panel legacy mounts at the bottom of the trains
 * and intercity tabs.
 *
 * The data is a snapshot of sampled travel days, not a live fare. Buses carry one set per travel date
 * (`buses.dates` + `buses.sets[date]`); trains carry one set. Every row repeats its own travel and read dates, and
 * RoutePrice refuses to print a price without them, so the panel can never show a number without also saying which
 * day it covers and which day it was read. Nothing here upgrades a sample to a fixed fare or hides an unconfirmed one.
 *
 * The two kinds are dated by their own sets: the bus pair must never label trains (the old scalar pair was the bus
 * pair only). `Index.datesFor(kind)` is the one place that decides; the kept `travelDate`/`fetchedAt` fields are the
 * first bus set's pair, for the existing panel, until it switches to `datesFor(kind)` with a bus-day picker.
 *
 * Pure: no Android types, so the fixture compares it with the legacy component case by case.
 */
object TransportPrices {
    /** Legacy PAGE: rows shown before «اعرض أكتر». */
    const val PAGE = 30

    const val INDEX_ASSET = "data/transportPrices.index.json"
    fun chunkAsset(mode: String, file: String) = "data/transportPrices/$mode/$file"

    /**
     * One origin's chunk file. `sha256` is the digest the published index carries for that file (trains carry it
     * today, buses do not yet); empty means the index published none, and the reader then verifies the chunk by its
     * declared row count and its own dates instead.
     */
    data class Origin(
        val origin: String,
        val file: String,
        val rows: Int,
        val destinations: List<String>,
        val sha256: String = "",
    )

    /** The read dates one section may claim: a set read across two days carries a range, not one day. */
    data class Dates(val travelDate: String, val fetchedAt: String, val fetchedFrom: String = "", val fetchedTo: String = "") {
        /** The day the read happened on; a set that carries a clock keeps it in [readFromTime]. */
        fun readFrom(): String = fetchedFrom.ifEmpty { fetchedAt }.take(10)
        fun readTo(): String = fetchedTo.ifEmpty { fetchedAt }.take(10)
        /** The clock the read started at, when the set recorded one - empty when it did not. */
        fun readFromTime(): String = fetchedFrom.takeIf { it.length > 10 } ?: ""
        fun readToTime(): String = fetchedTo.takeIf { it.length > 10 } ?: ""
        fun singleReadDay(): Boolean = readFrom().isEmpty() || readFrom() == readTo()
    }

    /**
     * One train travel day's set. `files` is the set's own list, read as written: a file's name is never derived
     * from the date, because a set may be published in more than one chunk and only the index knows how it was cut.
     */
    data class TrainSet(
        val date: String,
        val travelDate: String,
        val fetchedAt: String,
        val fetchedFrom: String,
        val fetchedTo: String,
        val rows: Int,
        val files: List<Origin>,
        /**
         * The index's own verdict on the day, or null when it published none. There is no fallback: the published
         * index is the single source of truth for a day's completeness (main, 20 Dec), so a day the file says
         * nothing about is carried as no verdict at all, not as «incomplete» and not as complete.
         */
        val complete: Boolean?,
        /** Rows the set promises minus rows its files promise; negative means the files promise more than the set. */
        val rowGap: Int,
        /** True when every file entry names its origin, so the day can offer an origin picker. */
        val labelled: Boolean,
    )

    /** One bus travel day's set, in the index's own order. */
    data class BusSet(
        val date: String, val travelDate: String, val fetchedAt: String, val fetchedFrom: String,
        val fetchedTo: String, val total: Int, val origins: List<Origin>,
        /**
         * The index's own verdict on the day, or null when it published none. A bus day's completeness is the
         * publisher's judgement and never a row-count threshold: 20 Dec 2026 carries 1,255 rows against the
         * widest day's 1,685 and is a whole day — it read 3,192 GoBus pairs and 3,080 SuperJet pairs with zero
         * read errors, and its own note calls it complete (main, 20 Dec). Null means the file said nothing,
         * and nothing is not «incomplete».
         */
        val complete: Boolean? = null,
    )

    /**
     * Today in Cairo, as a date string. The prices are read at midnight and a day rolls over before the nightly read
     * finishes, so "today" has to be computed when the screen opens, never taken from the file's stored scalar
     * (main, 22 Dec). Extracted so a test can state the day instead of depending on the calendar.
     */
    fun cairoToday(): String =
        runCatching { java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString() }.getOrNull().orEmpty()

    /** An ISO-8601 instant from the index, or null when it is empty or is not a real instant. */
    fun parseInstant(raw: String): Long? =
        if (raw.isBlank()) null
        else runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()

    /**
     * The whole hours to put in the freshness warning, or null when there is nothing to say.
     *
     * The web's rule, transferred as it stands (main, 23 Dec): a missing or unreadable stamp is SILENT - no warning
     * and no claim of freshness; the warning appears only when the read is MORE than 26 hours old (26 exactly does
     * not warn); and the number printed is the hours rounded down. The app reads the live index at runtime, so a
     * person in the app must see the same warning a person on the site sees.
     */
    fun staleHours(nowMs: Long, readFinishedAtMs: Long?): Int? {
        val stamp = readFinishedAtMs ?: return null
        val hours = (nowMs - stamp).toDouble() / 3_600_000.0
        if (hours <= 26.0) return null
        return kotlin.math.floor(hours).toInt()
    }

    data class Index(
        val travelDate: String,
        val fetchedAt: String,
        val trains: List<Origin>,
        val buses: List<Origin>,
        /** One set per bus travel date, in the index's own order; empty on a legacy single-set index. */
        val busSets: List<BusSet> = emptyList(),
        /** The trains' own dates; never the bus pair. */
        val trainsDates: Dates = Dates("", ""),
        /** The first bus set's dates (with its read range); the same pair `travelDate`/`fetchedAt` carry. */
        val busesDates: Dates = Dates("", ""),
        /**
         * The totals the index publishes for each side, or 0 when it publishes none. The batch gate compares them
         * with the rows its own origins promise, so a publish that lost a whole set is refused rather than shown.
         */
        val busesTotal: Int = 0,
        val trainsTotal: Int = 0,
        /** One set per train travel date, in the index's own order; empty on an index that predates the sets. */
        val trainSets: List<TrainSet> = emptyList(),
        /**
         * The newest bus day the file carries when it is published and NOT complete, and the day the section
         * actually opens on. Null when the newest day is whole or unknown. The screens use it to say which day
         * they are showing instead of letting a partial day pass for a whole one (main, 25 Dec).
         */
        val partialNewestBus: Pair<String, String>? = null,
        /**
         * The day the index was built for, when a caller stated one. Null in the app, where the answer is always
         * Cairo today; a test passes a date so the day it asserts does not depend on when the suite runs.
         */
        val todayOverride: String? = null,
        /**
         * When the publisher finished the read that produced this index, from `meta.readFinishedAt`, as epoch millis.
         * Null when the field is missing or is not a valid instant - and null means SILENT: no warning, and never a
         * claim that the numbers are fresh (main, 23 Dec, the web's own rule).
         */
        val readFinishedAtMs: Long? = null,
    ) {
        /**
         * The origins a panel must list for the day it is showing.
         *
         * Trains used to return the flat list whatever the title said: the title took today's date (panelDatesFor) while
         * the files stayed the newest published day's, so one screen said 21 December and loaded 22 December's rows
         * (review, 21 Dec). The flat list is only right when the index carries no complete set for today.
         */
        fun origins(mode: String): List<Origin> = if (mode == "train") todayTrainSet?.files ?: trains else buses

        /** Today's complete train set, when the index publishes one; null otherwise. */
        val todayTrainSet: TrainSet? get() = todayTrainDates?.let { dates -> trainSets.firstOrNull { it.date == dates.travelDate } }

        /** The origins for one bus travel date; a date the index does not carry yields no origins, never another day's. */
        fun origins(mode: String, busDate: String?): List<Origin> {
            if (mode == "train" || busDate.isNullOrEmpty()) return origins(mode)
            return busSets.firstOrNull { it.date == busDate }?.origins ?: emptyList()
        }

        /** The dates one kind may claim. Trains never fall back to the bus pair. */
        fun datesFor(kind: String): Dates = if (kind == "train") trainsDates else busesDates

        /**
         * The day a panel may put in its own title.
         *
         * Same as [datesFor] except for trains, and only when the index carries today as a complete set. The
         * published `dateScope` promises «the default is today when the index holds today», and the index does hold
         * today for trains — yet the trains panel titled itself with the newest complete day, so one app showed the
         * bus panel on 21 December and the trains panel on 22, with the published sentence describing neither.
         *
         * [datesFor] deliberately stays as published: the price batch names its chunk files from it
         * (`TransportPriceBatch.originFor`), and a flat list naming 22's files must not be looked up as 21's.
         */
        fun panelDatesFor(kind: String): Dates = if (kind == "train") todayTrainDates ?: trainsDates else busesDates

        /** Dates must come from the selected set, never the default day's snapshot. */
        fun selectedDates(kind: String, busDate: String?): Dates? {
            if (modeOf(kind) == "train" || busDate.isNullOrEmpty()) return panelDatesFor(kind)
            return busSets.firstOrNull { it.date == busDate }?.let {
                Dates(it.travelDate, it.fetchedAt, it.fetchedFrom, it.fetchedTo)
            }
        }

        /** Today's train set as dates, when the index publishes today as a complete set; null otherwise. */
        private val todayTrainDates: Dates? = runCatching {
            val today = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()
            trainSets.firstOrNull { it.date == today && it.complete == true }?.let { set ->
                Dates(set.travelDate.ifEmpty { set.date }, set.fetchedAt, set.fetchedFrom, set.fetchedTo)
            }
        }.getOrNull()

        /** The travel dates the bus picker offers, in the index's own order. */
        fun busDates(): List<String> = busSets.map { it.date }

        /** The train set for one travel date, or null when the index does not carry that day. */
        fun trainSet(date: String): TrainSet? = trainSets.firstOrNull { it.date == date }

        /**
         * The day on screen is today and the publisher has not marked it complete: the web derives its `running`
         * state exactly that way (`date === today && !complete`, main, 20 Dec) and prints one line about it. Same
         * derivation here — it is a calculation over the published fields, not a new field in the file, and no day
         * is judged beyond what the file already says.
         */
        fun busDayRunning(day: String): Boolean {
            // Cairo today, computed here rather than stored (main, 22 Dec): this is a question about now, and the
            // file's scalar can still name yesterday while the nightly read is finishing. A test that states the day
            // passes it through the index, so the override still wins.
            val today = todayOverride ?: cairoToday()
            val set = busSets.firstOrNull { it.date == day } ?: return false
            return day == today && set.complete != true
        }

        /** The train travel dates the index carries, in its own order. */
        fun trainDates(): List<String> = trainSets.map { it.date }

        /** The days a picker may offer: published as complete, and with every file naming its origin. */
        fun trainDatesPickable(): List<String> = trainSets.filter { it.complete == true && it.labelled }.map { it.date }

    }

    /** Legacy `kind==='train'?'train':'bus'`. */
    fun modeOf(kind: String): String = if (kind == "train") "train" else "bus"

    private fun originsOf(v: Any?): List<Origin> = (v as? List<*>)?.mapNotNull { raw ->
        val m = raw as? JMap ?: return@mapNotNull null
        val origin = T.strOr(m["origin"])
        val file = T.strOr(m["file"])
        if (origin.isEmpty() || file.isEmpty()) return@mapNotNull null
        Origin(
            origin, file,
            (m["rows"] as? Double)?.toInt() ?: 0,
            (m["destinations"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
            T.strOr(m["sha256"]).trim().lowercase()
        )
    } ?: emptyList()

    /** The snapshot index, or null when the asset is not the shape this panel reads. */
    /** Cairo today as the panels compare against, honouring a test's stated day. */
    fun Index.cairoToday(): String = todayOverride
        ?: java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()

    /**
     * The day a screen opens on, derived from the sets themselves at read time (main, 22 Dec, matching the web's
     * d80e8c05): today when the sets carry it, else the nearest COMPLETE day after it, else the last complete day,
     * else the last day the file carries at all. [today] is Cairo today as the caller computed it. Returns null when
     * there are no sets, so the caller can fall back to the published pair.
     */
    internal fun openDayFor(days: List<Pair<String, Boolean?>>, today: String): String? {
        if (days.isEmpty()) return null
        val dates = days.map { it.first }.filter { it.isNotEmpty() }.sorted()
        if (dates.isEmpty()) return null
        // Today wins unless the publisher has SAID it is incomplete (main, 25 Dec): a day still being read
        // (`complete` absent) is today and stays today; a day published with complete = false is a partial day -
        // 670 bus rows against 1424 - and opening on it shows a hole as if it were the whole day. Those fall
        // through to the last complete day below.
        val completeOf = { d: String -> days.firstOrNull { it.first == d }?.second }
        dates.firstOrNull { it == today && completeOf(it) != false }?.let { return it }
        val completeAfter = dates.filter { it > today && completeOf(it) == true }
        completeAfter.firstOrNull()?.let { return it }
        val completeBefore = dates.filter { it < today && completeOf(it) == true }
        completeBefore.lastOrNull()?.let { return it }
        return dates.last()
    }

    fun index(root: Any?, todayOverride: String? = null): Index? {
        val r = root as? JMap ?: return null
        val meta = r["meta"] as? JMap ?: return null
        val sets = meta["sets"] as? JMap
        val busesObj = r["buses"] as? JMap ?: return null
        val trainsObj = r["trains"] as? JMap ?: return null
        val trainOrigins = originsOf(trainsObj["origins"])
        val busSetsRaw = busesObj["sets"] as? JMap
        // The dated train sets (main, 20 Dec, live on 21 Dec): each day lists its own files as {name, rows, sha256}.
        // The file list is read exactly as published - a name is never built from the date - and a day whose files
        // do not add up to the set's own row count is carried as incomplete rather than as a complete day.
        val trainSets = ((sets?.get("trainsByDate")) as? JMap)?.let { byDate ->
            byDate.keys.mapNotNull { key ->
                val date = key.toString()
                val set = byDate[key] as? JMap ?: return@mapNotNull null
                val sd = setDates(set)
                val files = (set["files"] as? List<*>)?.mapNotNull { raw ->
                    val f = raw as? JMap ?: return@mapNotNull null
                    val name = T.strOr(f["name"]).trim()
                    if (name.isEmpty()) return@mapNotNull null
                    // A file entry may carry the origin's own name (originAr/origin). When it does, the day's
                    // origin picker can be built from files[] alone; when it does not, the file name is kept as a
                    // placeholder and the set reports that it has no labels - a day with no labels is not offered
                    // as a pickable day, because a picker that lists file names is worse than no picker.
                    val label = T.strOr(f["originAr"]).ifEmpty { T.strOr(f["origin"]) }.trim()
                    Origin(
                        label.ifEmpty { name }, name,
                        (f["rows"] as? Double)?.toInt() ?: 0,
                        emptyList(),
                        T.strOr(f["sha256"]).trim().lowercase(),
                    )
                } ?: emptyList()
                val promised = (set["rows"] as? Double)?.toInt() ?: files.sumOf { it.rows }
                val listed = files.sumOf { it.rows }
                // The index's own `complete` is the reference when it publishes one: the web reads it and shows
                // it, so the app must not judge the same file differently. When it is absent, a day is complete
                // only when it reaches 90% of the widest day of its kind - a set that adds up internally but
                // carries one operator is a hole, not a complete day (main, 20 Dec). Missing data is worse than
                // no data: a day we are not sure of says it is incomplete instead of being shown as whole.
                // The publisher's own field, carried as it stands - nothing here judges the day.
                val published = set["complete"] as? Boolean
                val labelled = files.isNotEmpty() && files.all { it.origin != it.file }
                TrainSet(
                    date = date,
                    travelDate = sd.travelDate.ifEmpty { date },
                    fetchedAt = sd.fetchedAt,
                    fetchedFrom = sd.fetchedFrom,
                    fetchedTo = sd.fetchedTo,
                    rows = promised,
                    files = files,
                    complete = published,
                    rowGap = promised - listed,
                    labelled = labelled,
                )
            }
        }.orEmpty()
        // The 90%-of-the-widest-day threshold is gone (main, 20 Dec): the index publishes `complete` per day and
        // the web reads that field, so the app reads the same field and nothing is decided twice. A row count
        // cannot answer the question anyway — 19 Dec 2026 holds 1,272 rows and 21 Dec 1,401, both complete,
        // while 7 Dec holds 1,685: the number of rows follows how many origins run that day, not whether the
        // read finished. A day the file says nothing about is carried as incomplete, which is the safe answer.
        if (busSetsRaw != null) {
            // Multi-set shape (current snapshot): one bus set per travel date, in `buses.dates` order.
            val dates = (busesObj["dates"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            val busSets = dates.mapNotNull { d ->
                val s = busSetsRaw[d] as? JMap ?: return@mapNotNull null
                val sd = setDates(s)
                if (sd.travelDate.isEmpty()) return@mapNotNull null
                BusSet(
                    d, sd.travelDate, sd.fetchedAt, sd.fetchedFrom, sd.fetchedTo,
                    (s["total"] as? Double)?.toInt() ?: 0, originsOf(s["origins"]),
                    complete = s["complete"] as? Boolean,
                )
            }
            if (busSets.isEmpty() && trainOrigins.isEmpty()) return null
            // The default bus set is the NEWEST travel date, not the first in `dates` (main, 20 Dec): the picker
            // keeps its chronological order, but a screen that opens on the oldest day in the file shows the
            // stalest prices while a fresher set sits right next to it.
            // Today first, exactly as the web does it (main, 20 Dec): today's own set whenever the file carries
            // one - complete or not, and a day still being read counts as today - otherwise the newest complete
            // day, otherwise the newest day at all. Requiring `complete` here put the app on 21 December while the
            // web opened on 20, the same person seeing two different days in two places. The published index is
            // the single source of truth for which days exist and what each one holds; this only picks one.
            // todayOverride first (main, 22 Dec, diagnostic build 51196374278): this line computed the real Cairo
            // day and ignored the override the rest of the class honours, so a test that stated the day was answered
            // about today instead - and on a night when the file carries today, the override never got a say.
            val today = todayOverride
                ?: runCatching { java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString() }.getOrNull().orEmpty()
            // The day is derived from the sets at READ TIME, and the stored scalar never picks it (main, 22 Dec,
            // after the web fix d80e8c05). `meta.travelDateBuses` is written by transport-open-day at 00:01 Cairo,
            // whose cron is dead, so between midnight and the 02:30 read the scalar still names yesterday and the
            // app opened on yesterday while the file already carried today. openDayFor is the web's own order:
            // today when the sets carry it, else the nearest COMPLETE day after it (the 00:05 case - tomorrow is
            // already published before today's read lands), else the last complete day, else the last day at all.
            val firstBus = openDayFor(busSets.map { it.date to it.complete }, today)
                ?.let { picked -> busSets.firstOrNull { it.date == picked } }
            val busesDates = firstBus?.let { Dates(it.travelDate, it.fetchedAt, it.fetchedFrom, it.fetchedTo) }
                ?: setDates(sets?.get("buses")).takeIf { it.travelDate.isNotEmpty() }
                ?: Dates(T.strOr(meta["travelDateBuses"]), T.strOr(meta["fetchedAtBuses"]))
            // The flat `trains` list and the train dates stay exactly as the index publishes them (19 December,
            // main's contract): the dated sets are carried beside them for the day picker, and switching the
            // screen to them is its own change, not a side effect of reading the file.
            // Trains follow the same rule against their own sets, so the two panels can never disagree about the
            // day the way they did on 20 Dec. When the trains carry no dated sets at all, the published pair is all
            // there is and is used as before.
            val firstTrain = openDayFor(trainSets.map { it.date to it.complete }, today)
            val trainsDates = firstTrain?.let { d -> trainSets.firstOrNull { it.date == d } }
                ?.let { Dates(it.travelDate, it.fetchedAt, it.fetchedFrom, it.fetchedTo) }
                ?: setDates(sets?.get("trains")).takeIf { it.travelDate.isNotEmpty() }
                ?: Dates(T.strOr(meta["travelDateTrains"]), T.strOr(meta["fetchedAtTrains"]))
            val travelDate = busesDates.travelDate.ifEmpty { trainsDates.travelDate }
            val fetchedAt = busesDates.fetchedAt.ifEmpty { trainsDates.fetchedAt }
            // The publisher's own read stamp (main, 23 Dec). Parsed here so the panel never has to know the format,
            // and absent or unparseable is null rather than a guess.
            val readFinishedAt = parseInstant(T.strOr(meta["readFinishedAt"]))
            if (travelDate.isEmpty() || fetchedAt.isEmpty()) return null
            // The newest bus day the file carries, when the publisher says it is not complete and the section
            // opens on an earlier one (main, 25 Dec). The screens say so in words; nothing is silently dropped.
            val newestBus = busSets.maxByOrNull { it.date }
            val partialNewestBus = newestBus
                ?.takeIf { it.complete == false && firstBus != null && it.date > firstBus.date }
                ?.let { it.date to firstBus!!.date }
            return Index(
                travelDate, fetchedAt, trainOrigins, firstBus?.origins ?: emptyList(), busSets, trainsDates, busesDates,
                (busesObj["total"] as? Double)?.toInt() ?: 0,
                (trainsObj["total"] as? Double)?.toInt() ?: 0,
                trainSets,
                // Named from here on: `partialNewestBus` was declared between `trainSets` and `todayOverride`, so a
                // positional 11th argument landed on it and the named one then collided («An argument is already
                // passed for this parameter», 51692873854 on 878e4dbb).
                todayOverride = todayOverride,
                readFinishedAtMs = readFinishedAt,
                partialNewestBus = partialNewestBus,
            )
        }
        // Legacy single-set shape: one scalar pair for both kinds and a flat origins list on each side.
        val travelDate = T.strOr(meta["travelDate"])
        val fetchedAt = T.strOr(meta["fetchedAt"])
        if (travelDate.isEmpty() || fetchedAt.isEmpty()) return null
        val dates = Dates(travelDate, fetchedAt)
        // The same read stamp on the legacy shape: an index without the field stays silent, exactly as above.
        val readFinishedAt = parseInstant(T.strOr(meta["readFinishedAt"]))
        return Index(
            travelDate, fetchedAt, trainOrigins, originsOf(busesObj["origins"]), emptyList(), dates, dates,
            (busesObj["total"] as? Double)?.toInt() ?: 0,
            (trainsObj["total"] as? Double)?.toInt() ?: 0,
            trainSets,
            readFinishedAtMs = readFinishedAt,
        )
    }

    /** One set's dates, from the set itself; a set read across two days carries fetchedFrom/fetchedTo. */
    private fun setDates(v: Any?): Dates {
        val m = v as? JMap ?: return Dates("", "")
        // The set records when it was READ, which is not the day it travels and not the price date: a 21 December
        // set read on the 20th carries readStartedAt/readFinishedAt with a clock (main, 20 Dec). The clock is the
        // only honest reading time; priceFetchedAt is a date, and a set with no recorded time has none - it must
        // not be given one.
        val from = T.strOr(m["readStartedAt"]).ifEmpty { T.strOr(m["fetchedFrom"]) }
        val to = T.strOr(m["readFinishedAt"]).ifEmpty { T.strOr(m["fetchedTo"]) }
        // `fetchedAt` is the day the set was read; a newer publish stamps it with a clock, and the day is what every
        // caller prints. The clock itself lives in `from`/`to`, which keep it whole.
        val fetched = RoutePrice.day(m["fetchedAt"]).ifEmpty { T.strOr(m["fetchedAt"]) }
        return Dates(T.strOr(m["travelDate"]), fetched, from, to)
    }

    /**
     * Destinations from the loaded rows, not from the index: the current index carries no per-origin destination
     * list, so the picker reads the rows it describes — one copy of the list cannot drift from its rows.
     * Mirrors legacy's `tos` (distinct, sorted).
     */
    fun destinations(rows: List<JMap>?): List<String> {
        if (rows == null) return emptyList()
        val seen = LinkedHashSet<String>()
        for (row in rows) {
            val d = T.strOr(row["destinationAr"]).ifEmpty { T.strOr(row["destination"]) }.trim()
            if (d.isNotEmpty()) seen.add(d)
        }
        return seen.sorted()
    }

    /**
     * The summary line, in the words of what it holds (main, 25 Dec): the row used to end in «(عينة)», which told a
     * person the prices were a sample without saying what they were a sample OF. The numbers are the lowest price
     * the operators published for a route and class on that travel day, so the title says exactly that - «أقل سعر
     * ظاهر» - and the amber note under it keeps the rest of the truth (one day only, not a fixed fare, partial
     * coverage). No word claims a complete list and no word calls the source a sample.
     */
    fun title(kind: String, travelDate: String): String =
        (if (kind == "train") TransitServicesChrome.tr("أسعار قطارات — أقل سعر ظاهر ليوم ")
        // Ahmed read this card as a second copy of the board above it (his frame, 26 Dec): it is not a board, it
        // is a directory of fares the companies publish, so the title says so before it says the number.
        else TransitServicesChrome.tr("دليل أسعار مسجّل من مواقع الشركات — أقل سعر ظاهر ليوم ")) +
            DateFormat.dmy(travelDate)

    /**
     * The amber line: the day the sample covers and what it does not cover.
     * The read date is source filler — sources/dates live in «حسابي» >
     * «مصادر المعلومات» only (Ahmed). The real warnings stay: one travel
     * day only, not a fixed price, partial coverage.
     */
    fun sampleNote(kind: String, dates: Dates): String =
        TransitServicesChrome.tr("أقل سعر ظاهر لرحلات يوم ") + DateFormat.dmy(dates.travelDate) + TransitServicesChrome.tr(" فقط") +
            TransitServicesChrome.tr(". مش سعر ثابت، وأيام تانية ممكن تفرق. ") + coverage(kind)

    fun sampleNote(kind: String, travelDate: String, fetchedAt: String): String =
        TransitServicesChrome.tr("أقل سعر ظاهر لرحلات يوم ") + DateFormat.dmy(travelDate) + TransitServicesChrome.tr(" فقط") +
            TransitServicesChrome.tr(". مش سعر ثابت، وأيام تانية ممكن تفرق. ") + coverage(kind)

    fun coverage(kind: String): String = if (kind == "train")
        TransitServicesChrome.tr("التغطية جزئية: القاهرة والإسكندرية لكل المحطات الأونلاين، وباقي الخطوط مش كلها.")
    else
        TransitServicesChrome.tr("مش كل خطوط جو باص وسوبر جيت ولا باقي الشركات. أسماء محطات سوبر جيت من الشركة إنجليزي فقط، والعربي المعروض هو اسم المدينة.")

    val TRAIN_SOURCE = TransitServicesChrome.tr("حجز تذاكر السكة الحديد (ENR)") to "https://obs.enr.gov.eg/"
    val BUS_SOURCES = listOf("جو باص" to "https://go-bus.com/", "سوبر جيت" to "https://www.superjet.com.eg/")
    fun sources(kind: String): List<Pair<String, String>> = if (kind == "train") listOf(TRAIN_SOURCE) else BUS_SOURCES

    /** Legacy prints this right after the source links: the data is the operator's, not Rafeeq's. */
    val SOURCES_TAIL = TransitServicesChrome.tr("(مواقع الشركات نفسها، مش رفيق)")

    val INDEX_FAILED = TransitServicesChrome.tr("القائمة ما اتحمّلتش. جرّب تاني.")
    val ROWS_FAILED = TransitServicesChrome.tr("أسعار الخط ده ما اتحمّلتش. جرّب تاني.")
    val EMPTY = TransitServicesChrome.tr("مفيش رحلات مقروءة للخط ده في يوم السفر ده. ده مش معناه إن مفيش رحلات.")
    val FROM = TransitServicesChrome.tr("من")
    val TO = TransitServicesChrome.tr("إلى")
    fun more(n: Int) = TransitServicesChrome.tr("اعرض أكتر ({n})", mapOf("n" to n))

    /**
     * Legacy `shown`: the rows for the picked destination, trains ordered by departure time and buses by starting
     * price. Both comparators are total on the shipped snapshot (every row carries departAr, every bus row carries
     * startFrom), so the order is the same as the legacy sort.
     */
    fun shown(rows: List<JMap>?, to: String, mode: String): List<JMap> {
        if (rows == null || to.isEmpty()) return emptyList()
        val picked = rows.filter { row ->
            val d = T.strOr(row["destinationAr"]).ifEmpty { T.strOr(row["destination"]) }
            d.trim() == to
        }
        return if (mode == "train") picked.sortedBy { T.strOr(it["departAr"]) }
        else picked.sortedBy { (it["startFrom"] as? Double) ?: 0.0 }
    }

    /**
     * Live seats the source published for this row (`seatsAvailable`).
     * Absent / null / negative means the source carried no count: the
     * chip hides, never a guessed zero. A real 0 stays 0 («مفيش مقاعد»).
     */
    fun seatsAvailable(r: JMap): Int? = when (val v = r["seatsAvailable"]) {
        is Double -> v.toInt().takeIf { it >= 0 && v == it.toDouble() }
        is Int -> v.takeIf { it >= 0 }
        is String -> v.trim().toIntOrNull()?.takeIf { it >= 0 }
        else -> null
    }

    /**
     * A stored service class is drawn only when it names a real class. The "unspecified" sentinel and a blank are not
     * classes, so neither is printed, and the separator is never left dangling when the class is the missing part.
     */
    private fun classText(raw: Any?): String =
        T.strOr(raw).trim().takeIf { it.isNotEmpty() && it != TransitCommunity.SERVICE_CLASS_NONE }.orEmpty()

    /** Row heading: the train number with its type and class, or the operator with its class for a bus. */
    fun headLine(mode: String, r: JMap): String = if (mode == "train") {
        // The 21 December read carries the same label in trainTypeAr and serviceClassAr («ثالثة تهوية»), and printing
        // both put the same words on the card twice. The type is skipped when it says what the class already says.
        val cls = classText(r["serviceClassAr"])
        val type = T.strOr(r["trainTypeAr"]).trim().takeIf { it.isNotEmpty() && it != cls }.orEmpty()
        TransitServicesChrome.tr("قطار ") + T.strOr(r["trainNumber"]) +
            type.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty() +
            cls.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
    } else listOf(T.strOr(r["operator"]).trim(), classText(r["serviceClass"]))
        .filter { it.isNotEmpty() }.joinToString(" · ")

    private fun place(name: String, station: String): String =
        name + station.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()

    /** Route line: Arabic city names, the operator's station names where they exist, then times and duration. */
    fun routeLine(mode: String, r: JMap): String {
        val from = place(T.strOr(r["originAr"]).ifEmpty { T.strOr(r["origin"]) }, T.strOr(r["originStationAr"]))
        val to = place(T.strOr(r["destinationAr"]).ifEmpty { T.strOr(r["destination"]) }, T.strOr(r["destinationStationAr"]))
        var line = "$from ← $to"
        if (mode == "train") {
            val dep = T.strOr(r["departAr"])
            val arr = T.strOr(r["arriveAr"])
            if (dep.isNotEmpty() && arr.isNotEmpty()) line += " · $dep ← $arr"
        }
        val dur = r["durationMinutes"] as? Double
        if (dur != null && dur != 0.0) line += " · " + T.str(dur) + TransitServicesChrome.tr(" دقيقة")
        return line
    }

    /**
     * The English station line legacy adds under a bus row: the operator publishes English names only, so the row
     * shows both rather than letting the Arabic city name look like a station name.
     */
    fun stationEnLine(mode: String, r: JMap): String? {
        if (mode != "bus") return null
        val en = T.strOr(r["origin"])
        if (en.isEmpty()) return null
        if (T.strOr(r["originAr"]).isEmpty() && T.strOr(r["destinationAr"]).isEmpty()) return null
        return en + " ← " + T.strOr(r["destination"])
    }
}
