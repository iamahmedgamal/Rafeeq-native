package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The dated-price panel against the snapshot the app actually ships. Every expectation below was produced by running
 * the legacy component's own expressions on the same files, so a change here means the port and legacy disagree.
 */
class TransportPricesTest {

    private fun asset(path: String): File {
        val roots = listOf("src/main/assets/", "app/src/main/assets/")
        return roots.map { File(it + path) }.firstOrNull { it.exists() } ?: error("missing bundled asset $path")
    }

    // The shipped snapshot is PLAIN JSON: transportPrices.index.json and the train-*/bus-* chunks are
    // stored uncompressed (the .json.gz twins are orphans, not what INDEX_ASSET/chunkAsset name). Gunzipping
    // plain JSON throws ZipException ("Not in GZIP format") on every test that reads the index.
    private fun text(path: String): String =
        asset(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private val index: TransportPrices.Index by lazy {
        TransportPrices.index(MiniJson.parse(text(TransportPrices.INDEX_ASSET)))!!
    }

    private fun rows(mode: String, file: String): List<JMap> =
        (MiniJson.parse(text(TransportPrices.chunkAsset(mode, file))) as List<*>).filterIsInstance<JMap>()

    /**
     * The bundled index exactly as the file publishes it. Expectations about which days exist, which flag a day
     * carries and what a day's total is get read from here instead of being written into the test: a literal date or
     * row count goes red the morning the index carries a different day and says nothing about the app (21 Dec 2026:
     * the written total 21,104 turned red with every chunk still matching the rows its own index entry promises).
     */
    private val published: JMap by lazy { MiniJson.parse(text(TransportPrices.INDEX_ASSET)) as JMap }

    /**
     * The train chunk the flat list actually names. Written down as a file name it goes red the morning the header
     * day moves and says nothing about the app (21 Dec 2026: `train-1221-01.json` was read by five tests and would
     * have failed the build the day 21 December left the bundle).
     */
    private val headerTrainFile: String get() = index.trains.first().file
    private fun headerTrainRows(): List<JMap> = rows("train", headerTrainFile)
    private fun obj(v: Any?): JMap? = v as? JMap
    private fun publishedSets(): JMap? = obj(obj(published["meta"])?.get("sets"))
    private fun publishedBusSets(): JMap? = obj(obj(published["buses"])?.get("sets"))

    /** 2026-12-20 -> 20/12/2026, the shape the titles print. */
    private fun ddmmyyyy(iso: String): String = iso.split("-").let { "${it[2]}/${it[1]}/${it[0]}" }

    @Test fun theDatedTrainSetsAreReadFromTheirOwnFileLists() {
        // main, 20 Dec (live on 21 Dec): meta.sets.trainsByDate[date] = { travelDate, fetchedAt, rows, files[] }.
        // A synthetic index, because the bundled asset does not carry files[] yet: the file names come from
        // files[] as published - never built from the date - and a day counts as complete only when its files add
        // up to the set's own row count.
        val json = """
        {"meta":{"sets":{"trains":{"travelDate":"2026-12-19","fetchedAt":"2026-12-18"},
          "trainsByDate":{
            "2026-12-21":{"travelDate":"2026-12-21","fetchedAt":"2026-12-20","rows":300,"complete":true,
              "readStartedAt":"2026-12-20T01:21:12+02:00","readFinishedAt":"2026-12-20T01:39:14+02:00",
              "files":[{"name":"train-1221-01.json","rows":200,"sha256":"AA","originAr":"القاهرة","origin":"Cairo"},
                       {"name":"train-1221-02.json","rows":100,"sha256":"BB","originAr":"الإسكندرية","origin":"Alexandria"}]},
            "2026-12-20":{"travelDate":"2026-12-20","fetchedAt":"2026-12-20","rows":500,"complete":false,
              "readFinishedAt":"2026-12-20T00:53+02:00",
              "files":[{"name":"train-1220-01.json","rows":400,"sha256":"CC"}]},
            "2026-12-19":{"travelDate":"2026-12-19","fetchedAt":"2026-12-18","rows":150,
              "files":[{"name":"train-1219-01.json","rows":150,"sha256":"DD"}]}}},
          "travelDateBuses":"2026-12-20","fetchedAtBuses":"2026-12-20",
          "travelDate":"2026-12-19","fetchedAt":"2026-12-18"},
         "buses":{"origins":[],"total":0},
         "trains":{"origins":[{"origin":"القاهرة","file":"train-1219-01.json","rows":150}],"total":150}}
        """.trimIndent()
        val idx = TransportPrices.index(MiniJson.parse(json))!!

        assertEquals(listOf("2026-12-21", "2026-12-20", "2026-12-19"), idx.trainDates())
        val d21 = idx.trainSet("2026-12-21")!!
        assertEquals(listOf("train-1221-01.json", "train-1221-02.json"), d21.files.map { it.file })
        // A labelled day can offer an origin picker; the labels come from the entry, not from the file name.
        assertEquals(listOf("القاهرة", "الإسكندرية"), d21.files.map { it.origin })
        assertTrue(d21.labelled)
        assertEquals(listOf("2026-12-21"), idx.trainDatesPickable())
        assertEquals(300, d21.files.sumOf { it.rows })
        assertEquals(true, d21.complete)
        assertEquals(0, d21.rowGap)
        // The clock is the set's own read time, never the travel date and never the price date.
        assertEquals("2026-12-20T01:21:12+02:00", d21.fetchedFrom)
        assertEquals("2026-12-20T01:39:14+02:00", d21.fetchedTo)
        assertEquals("2026-12-20", d21.fetchedAt)
        // The published flag is the reference: 20 Dec says false in the file, and the app does not argue with it.
        // The 90% row-count threshold is gone, so the file is the only thing that decides (main, 20 Dec).
        val d20 = idx.trainSet("2026-12-20")!!
        assertEquals(false, d20.complete)
        assertEquals(100, d20.rowGap)
        // 20 Dec has no origin labels in this fixture, so it is not offered as a pickable day even when complete.
        assertTrue(!d20.labelled)
        // 19 Dec publishes no flag at all, and no flag means NO verdict: not «incomplete», and not a local
        // judgement filling the gap. The published index is the only source of truth for a day's completeness.
        assertNull(idx.trainSet("2026-12-19")!!.complete)
        // trainDayComplete() was removed: no caller, and its fallback answered «complete» for an index with no
        // data at all. The day's own flag is the answer, and it is read from the set.
        // No recorded clock means no clock, not a time borrowed from the date.
        assertEquals("", idx.trainSet("2026-12-19")!!.fetchedTo)
        assertEquals("2026-12-20T00:53+02:00", d20.fetchedTo)
        // The flat list the screens read stays on the day the index publishes in trains.origins (19 Dec).
        assertEquals("2026-12-19", idx.datesFor("train").travelDate)
        assertEquals(listOf("train-1219-01.json"), idx.trains.map { it.file })
    }

    @Test fun theBundledIndexCarriesTheLiveFileLists() {
        // The bundled index and the deployment are the same shape (main, 20 Dec): every train day lists its own
        // files, and the rows add up. Offline and online must not disagree about how a day is cut.
        // The days are the file's own (main, 20 Dec: a past day leaves the file), read from the same JSON rather
        // than written here: a written pair goes red the morning the file carries another day and proves nothing.
        val publishedTrainDays = obj(publishedSets()?.get("trainsByDate"))
            ?: error("the bundled index publishes no train sets")
        assertEquals(publishedTrainDays.keys.map { it.toString() }, index.trainDates())
        // A loop over an empty list would pass without asking anything: the published list itself has to be there.
        assertTrue("the bundled index publishes at least one train day", publishedTrainDays.keys.isNotEmpty())
        assertTrue("the app reads at least one train day", index.trainDates().isNotEmpty())
        for (date in index.trainDates()) {
            val set = index.trainSet(date)!!
            assertEquals("$date file count", 39, set.files.size)
            assertEquals("$date rows", set.rows, set.files.sumOf { it.rows })
            // The index publishes `complete` and the web reads it, so the app reads the same field instead of
            // judging the same file differently (main, 20 Dec). The expected value is that day's own flag in the
            // file, not a day written here.
            assertEquals("$date complete", obj(publishedTrainDays[date])?.get("complete") as? Boolean, set.complete)
            assertTrue("$date names are the published ones", set.files.all { it.file.endsWith(".json") })
        }
    }

    @Test fun theIndexCarriesTheSnapshotDates() {
        // Multi-set snapshot: each kind claims its own dates. The default bus day is today's own set whenever the
        // file carries one, complete or not (main, 20 Dec: the web's own rule) - requiring `complete` opened the
        // app on 21 December while the web stayed on 20, the same person seeing two different days in two places.
        // With more than one complete day in the bundle the expected day is worked out by that rule, not hardcoded:
        // a literal 20/12 would go red by itself the next morning and say nothing about the app.
        // Cairo, not the JVM default (main, 22 Dec): these three pins compared the app's Cairo day against
        // `LocalDate.now()`, which is UTC on the CI runner, so between 22:00 and 24:00 UTC (00:00-02:00 in Cairo)
        // they disagreed with the app by one day and went red on their own - the picker was right, the test's
        // clock was in another zone. Every date here is the day the user lives in.
        val today = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()
        // Today's own set only when the publisher has not said it is incomplete (main, 25 Dec): a day published
        // with complete = false is a partial day, and the index opens on the last complete one instead. This mirrors
        // openDayFor rather than restating it with the old rule, which is what went red on 51689913049.
        val defaultDay = index.busSets.firstOrNull { it.date == today && it.complete != false }
            ?: index.busSets.filter { it.complete == true }.maxByOrNull { it.travelDate }
        // No complete bus day and no today of our own is a REAL state, not a broken test (main, 25 Dec): the
        // publisher reads the newest day before it marks it complete, and in between every set in the file is
        // either partial or unknown. The `!!` that used to sit on the line above crashed on that state and said
        // nothing about the data. Neither branch is a skip: both assert the same invariant - the day the screen
        // opens is a day the file really carries, with that day's own stamp, its 39 train chunks and its own
        // origins - and the partial branch additionally requires the file to SAY the newest day is incomplete.
        if (defaultDay != null) {
            assertEquals(defaultDay.travelDate, index.travelDate)
            assertEquals(defaultDay.fetchedAt, index.fetchedAt)
            assertEquals(39, index.trains.size)
            // The default day's own origins, one file per operator per origin: an origin served by two operators
            // needs a file each, so the chunk count is never the origin count.
            assertEquals(defaultDay.origins.size, index.buses.size)
        } else {
            assertTrue("the bundle carries no bus day at all", index.busSets.isNotEmpty())
            val newest = index.busSets.maxByOrNull { it.date }
            assertNotNull("the bundle carries no bus day to open", newest)
            // assertNotNull does not narrow the type, so the day is named once here instead of being re-nulled
            // on every line below (and `newest?.origins.size` does not compile: `?.origins` is a nullable list).
            val opened = newest!!
            assertEquals(
                "no bus day is complete, so the newest one has to say it is incomplete",
                false,
                opened.complete,
            )
            assertEquals("the newest bus day is the one the screen opens", opened.travelDate, index.travelDate)
            assertEquals(opened.fetchedAt, index.fetchedAt)
            assertEquals(39, index.trains.size)
            assertEquals(opened.origins.size, index.buses.size)
        }
        // The trains' own dates are whatever the file's trains set names: the app never borrows the bus pair, and a
        // date written here would pin the calendar instead of the rule.
        // The app's train day against the published set FOR THAT DAY, not against the published scalar (23 Dec 2026).
        // `meta.sets.trains` names the newest published day; the app opens today when the sets carry it, which is the
        // rule the picker follows and the reason the two stopped matching the morning the 24 December bundle landed
        // while today was still the 23rd. The invariant being held is the one that matters: the day the app shows is
        // a day the index really publishes, with the index's own dates for it - not a date the app invented, and not
        // the bus pair borrowed for trains.
        val publishedTrainDates = obj(publishedSets()?.get("trains"))
        val appTrainDay = index.datesFor("train").travelDate
        val publishedTrainDay = obj(obj(published["trains"])?.get("sets"))?.let { sets -> obj(sets[appTrainDay]) }
        assertNotNull("the app opened a train day the index does not publish: $appTrainDay", publishedTrainDay)
        assertEquals(T.strOr(publishedTrainDay?.get("travelDate")), appTrainDay)
        assertEquals(T.strOr(publishedTrainDay?.get("fetchedAt")), index.datesFor("train").fetchedAt)
        // And the published scalar is still one of the days the file carries, so the two can only differ by the rule.
        val publishedTrainDatesList = obj(obj(published["trains"])?.get("sets"))?.keys.orEmpty()
        assertTrue(T.strOr(publishedTrainDates?.get("travelDate")) in publishedTrainDatesList)
        // The pin moves with the data, in the same commit (main, 20 Dec). 19 and 21 December were refused until
        // the web published their origin file names without spaces or brackets; on 20 Dec it did, the batch gate
        // took both, and their 199 origin chunks came with them (main: «شغّل المزامنة وخلّي الباندل فيه ٢٠ و٢١»).
        // Yesterday, today, tomorrow — exactly what the published index carries (main, 20 Dec: «إمبارح/النهاردة/بكرة
        // وبس»). The four older days the bundle used to ship are gone: offline they let the app open a whole past day
        // and read it as current, which is worse than not having it. A day here that the index does not publish is a
        // sync fault, and scripts/sync-prices-files.py now fails the build for it.
        val publishedBusDates = (obj(published["buses"])?.get("dates") as? List<*>)?.map { it.toString() }.orEmpty()
        assertEquals(publishedBusDates, index.busDates())
    }

    @Test fun everyBusDayShipsItsChunksAndAddsUp() {
        // A day the index carries but whose chunks are missing is worse than a day it does not carry: the picker
        // offers it and the screen opens on nothing. So every carried day has to have every origin file here, each
        // holding exactly the rows the index promises, and the origins have to add up to the day's own total.
        for (set in index.busSets) {
            var listed = 0
            for (o in set.origins) {
                val n = rows("bus", o.file).size
                assertEquals("${set.date} ${o.file} rows", o.rows, n)
                listed += n
            }
            assertEquals("${set.date} origins add up", set.total, listed)
        }
    }

    @Test fun everyOriginChunkShipsAndHoldsTheRowCountTheIndexPromises() {
        var total = 0
        for (mode in listOf("train", "bus")) for (o in index.origins(mode)) {
            val n = rows(mode, o.file).size
            assertEquals("${o.file} rows", o.rows, n)
            total += n
        }
        // No written total (21 Dec 2026): the number moved from 21,104 to 21,336 with the calendar, not with a lost
        // row. The index now carries today's own bus set (1,412 rows, complete) and the default set is today's, so
        // origins("bus") is 21 Dec's 100 origins instead of the 20th's 1,180 - every file above still holds exactly
        // the rows the index promises for it. A literal turned that into a red build, so the check is the index's own
        // arithmetic: the chunks counted here are the flat train list plus the default bus set, and the bus side is
        // never silently empty. origins(mode) is that one set only; the other bus day lives in busSets.
        val defaultBus = index.busSets.firstOrNull { it.date == index.datesFor("bus").travelDate }
        assertTrue("the default bus day is one of the published sets", defaultBus != null)
        if (defaultBus == null) return
        assertTrue("the bus side is never silently empty", defaultBus.origins.isNotEmpty())
        // The train side is the set the panel lists, not the flat list: since 21 Dec the panel reads the dated set
        // for the day its title names, and the flat list is only its fallback. Summing the flat list here counted a
        // different day than the chunks above, which is exactly the mismatch this assertion exists to catch.
        assertEquals(
            "train rows plus the default bus day's published total",
            index.origins("train").sumOf { it.rows } + defaultBus.total,
            total,
        )
    }

    @Test fun aBusDayCarriesThePublishersOwnVerdictNotARowCountThreshold() {
        // The verdict is the published index's, copied as it stands (main, 20 Dec: «الباندل يمشي على الفهرس
        // المنشور بالحرف ... من غير أي حكم من عندنا»). On 20 Dec 2026 the web re-read the day and published 1,169
        // rows marked incomplete, so that is what the bundle holds - not the earlier 1,255-row read it had marked
        // complete, and not a row-count threshold of our own. 12 Dec is GoBus only, so it is incomplete too.
        // 07/08/09 carry no statement at all, and an absent verdict stays null — never «incomplete».
        val byDate = index.busSets.associateBy { it.date }
        // The bundle follows the file without arguing, so for every day it carries the flag and the total are that
        // day's own in the JSON. Writing 20 December's flag and its 1,180 rows down here turned the test red the
        // morning that day left the index, with the app unchanged.
        val rawBusSets = publishedBusSets() ?: error("the bundled index publishes no bus sets")
        // Same reason: an empty byDate would make the loop below assert nothing at all.
        assertTrue("the bundled index carries at least one bus day", byDate.isNotEmpty())
        for ((date, set) in byDate) {
            val raw = obj(rawBusSets[date]) ?: error("$date is carried without a published set")
            assertEquals("$date complete is the publisher's own flag", raw["complete"] as? Boolean, set.complete)
            assertEquals("$date total is the publisher's own number", (raw["total"] as? Double)?.toInt() ?: 0, set.total)
        }
    }

    @Test fun aRunningDayIsTodayAndNotComplete() {
        // The web derives `running` from the data it publishes (main, 20 Dec: `date === today && !complete`) and
        // prints one line about it. The app has to reach the same state from the same fields - a new field in the
        // index would be a second source of truth. Today's own set that is not marked complete is running;
        // yesterday's is not, a day marked complete is not, and a day the file does not carry is not.
        val today = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()
        val yesterday = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).minusDays(1).toString()
        val json = """
        {"meta":{"sets":{"buses":{"travelDate":"$today","fetchedAt":"$today"},
                         "trains":{"travelDate":"$yesterday","fetchedAt":"$yesterday"}},
                 "travelDateBuses":"$today","fetchedAtBuses":"$today",
                 "travelDateTrains":"$yesterday","fetchedAtTrains":"$yesterday"},
         "buses":{"dates":["$yesterday","$today"],"total":0,"sets":{
            "$yesterday":{"travelDate":"$yesterday","fetchedAt":"$yesterday","total":0,"origins":[],"complete":true},
            "$today":{"travelDate":"$today","fetchedAt":"$today","total":0,"origins":[],"complete":false}}},
         "trains":{"origins":[],"total":0}}
        """.trimIndent()
        val idx = TransportPrices.index(MiniJson.parse(json))!!
        assertTrue("today, not marked complete", idx.busDayRunning(today))
        assertTrue("yesterday is never running", !idx.busDayRunning(yesterday))
        assertTrue("a day the file does not carry is not running", !idx.busDayRunning("1999-01-01"))
    }

    @Test fun theTitleStatesTheSnapshotDay() {
        // The day comes from the index, not from a literal: the train header moved to 22 December on 21 Dec 2026 and
        // the written date went red while the title still printed its own day correctly.
        assertEquals("أسعار قطارات — أقل سعر ظاهر ليوم ${ddmmyyyy(index.datesFor("train").travelDate)}", TransportPrices.title("train", index.datesFor("train").travelDate))
        // The bus title prints whichever day the default rule lands on, so the format is pinned and the day is not.
        assertEquals("دليل أسعار مسجّل من مواقع الشركات — أقل سعر ظاهر ليوم ${ddmmyyyy(index.datesFor("bus").travelDate)}", TransportPrices.title("bus", index.datesFor("bus").travelDate))
    }

    @Test fun theSampleNoteStatesTheDayAndWhatTheSampleMisses() {
        assertEquals(
            "أقل سعر ظاهر لرحلات يوم ${ddmmyyyy(index.datesFor("train").travelDate)} فقط. مش سعر ثابت، وأيام تانية ممكن تفرق. " +
                "التغطية جزئية: القاهرة والإسكندرية لكل المحطات الأونلاين، وباقي الخطوط مش كلها.",
            TransportPrices.sampleNote("train", index.datesFor("train"))
        )
        // Read dates are source filler and never print on the screen (Ahmed).
        assertTrue(
            TransportPrices.sampleNote("bus", index.datesFor("bus"))
                .startsWith("أقل سعر ظاهر لرحلات يوم ${ddmmyyyy(index.datesFor("bus").travelDate)} فقط. ")
        )
        assertTrue(
            TransportPrices.sampleNote("bus", index.datesFor("bus"))
                .endsWith("مش كل خطوط جو باص وسوبر جيت ولا باقي الشركات. أسماء محطات سوبر جيت من الشركة إنجليزي فقط، والعربي المعروض هو اسم المدينة.")
        )
    }

    @Test fun aNewSnapshotDateReachesTheTitleWithoutTouchingTheString() {
        assertEquals("أسعار قطارات — أقل سعر ظاهر ليوم 05/01/2027", TransportPrices.title("train", "2027-01-05"))
    }

    @Test fun trainRowsAreFilteredToThePickedDestinationAndOrderedByDeparture() {
        // The chunk comes from the index and the destination from its own first row, so nothing here is pinned to a
        // day: the behaviour under test is that the rows are filtered to one destination and ordered by departure.
        val chunk = headerTrainRows()
        val destination = T.strOr(chunk.first()["destinationAr"])
        val shown = TransportPrices.shown(chunk, destination, "train")
        assertTrue("the chunk $headerTrainFile shows rows to $destination", shown.isNotEmpty())
        assertTrue("every row is for the picked destination", shown.all { T.strOr(it["destinationAr"]) == destination })
        val times = shown.map { T.strOr(it["departAr"]) }
        assertEquals(times.sorted(), times)
        // The heading prints the class once: the type is skipped when it says what the class already says.
        assertTrue(TransportPrices.headLine("train", shown.first()).startsWith("قطار"))
        assertTrue("the route line names both ends", TransportPrices.routeLine("train", shown.first()).contains("←"))
    }

    @Test fun busRowsAreOrderedByStartingPrice() {
        // Anchored on the bundle itself (21 Dec 2026): the 20 December chunk this read before left the bundle with
        // that day, and a test that reads a file nobody ships proves nothing. The behaviour under test is the
        // ordering and the headline, so the file and the destination come from the index and the rows decide the
        // rest - no date, no price and no id is written here.
        val set = index.busSets.last()
        val file = set.origins.first().file
        val rowsForFile = rows("bus", file)
        val destination = T.strOr(rowsForFile.first()["destinationAr"])
        val shown = TransportPrices.shown(rowsForFile, destination, "bus")
        assertTrue("the chunk $file shows rows for $destination", shown.isNotEmpty())
        val prices = shown.map { it["startFrom"] as Double }
        assertEquals(prices.sorted(), prices)
        assertTrue(
            "the operator leads the headline",
            TransportPrices.headLine("bus", shown.first()).startsWith(T.strOr(shown.first()["operator"])),
        )
    }

    @Test fun aStoredUnspecifiedClassIsNeverDrawnAsAClass() {
        // Same re-anchor as above: a shipped chunk, not a file that left the bundle on 20 Dec.
        val baseRows = rows("bus", index.busSets.last().origins.first().file)
        val base = TransportPrices.shown(baseRows, T.strOr(baseRows.first()["destinationAr"]), "bus").first()
        val sentinel = HashMap(base).apply { put("serviceClass", TransitCommunity.SERVICE_CLASS_NONE) }
        assertEquals(T.strOr(base["operator"]), TransportPrices.headLine("bus", sentinel))
        val blank = HashMap(base).apply { put("serviceClass", "") }
        assertEquals(T.strOr(base["operator"]), TransportPrices.headLine("bus", blank))
        val trainRows = headerTrainRows()
        val train = HashMap(TransportPrices.shown(trainRows, T.strOr(trainRows.first()["destinationAr"]), "train").first())
            .apply { put("serviceClassAr", TransitCommunity.SERVICE_CLASS_NONE) }
        val trainHead = TransportPrices.headLine("train", train)
        assertTrue(trainHead.startsWith("قطار"))
        assertTrue("the sentinel is never drawn as a class", !trainHead.contains(TransitCommunity.SERVICE_CLASS_NONE))
    }

    @Test fun aRowThatCarriesATrainTypeStillPrintsIt() {
        val trainRows = headerTrainRows()
        val row = HashMap(TransportPrices.shown(trainRows, T.strOr(trainRows.first()["destinationAr"]), "train").first())
            .apply { put("trainTypeAr", "تالجو") }
        assertTrue(TransportPrices.headLine("train", row).contains("تالجو"))
    }

    @Test fun aDestinationWithNoRowsShowsTheLegacyEmptyLineRatherThanNothing() {
        assertEquals(0, TransportPrices.shown(headerTrainRows(), "مدينة غير موجودة", "train").size)
        assertEquals(0, TransportPrices.shown(headerTrainRows(), "", "train").size)
        assertEquals(0, TransportPrices.shown(null, "القاهره", "train").size)
    }

    @Test fun aRowWithoutBothPriceDatesNeverShowsAPrice() {
        val bare: JMap = mapOf("startFrom" to 105.0, "priceTravelDate" to "2026-12-02")
        assertEquals("", RoutePrice.routePriceLabel(bare))
        assertEquals(
            "أرخص سعر ظاهر: من 436.1 ج (5 stars) لرحلة يوم 02/12/2026. مش سعر ثابت، بيتغير حسب اليوم والدرجة.",
            RoutePrice.routePriceLabel(
                mapOf(
                    "startFrom" to 436.1, "priceTravelDate" to "2026-12-02",
                    "priceFetchedAt" to "2026-11-30", "priceClass" to "5 stars"
                )
            )
        )
    }

    @Test fun bothSortOrdersAreTotalOnTheShippedSnapshot() {
        // The panel sorts trains by departure and buses by starting price; a row missing either field would order
        // differently from legacy (undefined in JS), so the snapshot is checked once here.
        for (o in index.trains) for (r in rows("train", o.file)) {
            assertTrue("${o.file} row without departAr", T.strOr(r["departAr"]).isNotEmpty())
            assertTrue("${o.file} row without price dates", RoutePrice.routePriceValid(r))
        }
        for (o in index.buses) for (r in rows("bus", o.file)) {
            assertTrue("${o.file} row without startFrom", r["startFrom"] is Double)
            assertTrue("${o.file} row without price dates", RoutePrice.routePriceValid(r))
        }
    }

    @Test fun seatsAvailableReadsThePublishedFieldAndHidesWhenAbsent() {
        assertEquals(12, TransportPrices.seatsAvailable(mapOf("seatsAvailable" to 12.0)))
        assertEquals(0, TransportPrices.seatsAvailable(mapOf("seatsAvailable" to 0.0)))
        assertNull(TransportPrices.seatsAvailable(mapOf("seatsAvailable" to null)))
        assertNull(TransportPrices.seatsAvailable(emptyMap()))
        assertNull(TransportPrices.seatsAvailable(mapOf("seatsAvailable" to -1.0)))
    }

    @Test fun theTrainPanelShowsTheDayItsTitleNames() {
        // A green title test once hid a lying screen (review, 21 Dec): the panel said today and loaded the newest
        // published day's files. So the promise is checked as a pair — the day in the title and the day the listed
        // files belong to — never the title alone.
        val day = index.panelDatesFor("train").travelDate
        val origins = index.origins("train")
        assertTrue("the trains panel lists nothing", origins.isNotEmpty())
        for (origin in origins) {
            val resolved = TransportPriceBatch.originFor(index, "train", origin.file)
            assertNotNull("file ${origin.file} resolves to no set", resolved)
            assertEquals("file ${origin.file} belongs to another day", day, resolved!!.second.travelDate)
        }
    }

    @Test fun theTrainPanelOpensOnTodayWhenTheIndexCarriesIt() {
        // Two panels in one app showed two travel days: buses on today's set and trains on the newest complete day,
        // while the published `dateScope` promises «the default is today when the index holds today». The panel's own
        // date now follows today; `datesFor` must not, because the price batch names its chunk files from it and a
        // flat list naming 22's files cannot be looked up as 21's.
        val today = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()
        val todays = index.trainSets.firstOrNull { it.date == today && it.complete == true }
        if (todays != null) {
            assertEquals(today, index.panelDatesFor("train").travelDate)
            assertEquals(todays.fetchedAt, index.panelDatesFor("train").fetchedAt)
        } else {
            assertEquals(index.trainsDates.travelDate, index.panelDatesFor("train").travelDate)
        }
        assertEquals(index.trainsDates, index.datesFor("train"))
        assertEquals(index.busesDates, index.panelDatesFor("bus"))
    }

    /**
     * The freshness warning, with the web's rule transferred as it stands (main, 23 Dec): silent when the index
     * carries no usable stamp, nothing at 26 hours exactly, and the hours rounded down in the line.
     */
    @Test fun theFreshnessWarningFollowsTheWebsRule() {
        val now = 1_800_000_000_000L
        val hour = 3_600_000L
        assertNull("no stamp is silent", TransportPrices.staleHours(now, null))
        assertNull("26 hours exactly does not warn", TransportPrices.staleHours(now, now - 26 * hour))
        assertEquals("a minute past 26 warns with 26", 26, TransportPrices.staleHours(now, now - 26 * hour - 60_000))
        assertEquals(30, TransportPrices.staleHours(now, now - 30 * hour - 59 * 60_000))
        assertNull("an empty or unreadable stamp parses to nothing", TransportPrices.parseInstant(""))
        assertNull(TransportPrices.parseInstant("not a time"))
        assertEquals(now, TransportPrices.parseInstant("2027-01-15T08:00:00Z"))
    }

    @Test fun theEnglishStationLineOnlyExistsForBusRowsThatCarryEnglishNames() {
        assertNull(TransportPrices.stationEnLine("train", headerTrainRows().first()))
        assertNull(TransportPrices.stationEnLine("bus", mapOf("origin" to "Cairo", "destination" to "Sohag")))
    }
}
