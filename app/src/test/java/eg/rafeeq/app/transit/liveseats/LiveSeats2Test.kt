package eg.rafeeq.app.transit.liveseats

import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LiveSeats2Test {

    private val date = LocalDate.of(2026, 12, 13)

    // ── HighJet fixture: verified row shape 2026-12-11 ──
    private fun highJetPayload(): Any = mapOf(
        "data" to listOf(
            mapOf(
                "id" to 620.0, "trip_name" to "C - H - 12 AM",
                "trip_date" to "2026-12-13T00:00:00.000000Z",
                "departure_time" to "00:00:00", "arrival_time" to "06:00:00",
                "route_name" to "cairo hurghada", "route_id" to 3.0,
                "currency_code" to "EGP", "base_price" to 425.0,
                "available_seats" to 45.0, "status" to "scheduled",
            ),
            mapOf(
                "id" to 621.0, "trip_date" to "2026-12-13T00:00:00.000000Z", "departure_time" to "08:00:00",
                "base_price" to 425.0, "available_seats" to 0.0, "status" to "scheduled",
            ),
            mapOf(
                "id" to 622.0, "departure_time" to "09:00:00",
                "available_seats" to 30.0, "status" to "cancelled",
            ),
        ),
    )

    @Test
    fun highJetParsesVerifiedShape() {
        val trips = HighJetLiveNormalizers.parseTrips(highJetPayload(), date, "القاهرة", "الغردقة")
        assertEquals(2, trips.size) // cancelled row dropped
        assertEquals(45, trips[0].seatsLeft)
        assertEquals(SeatsState.KNOWN, trips[0].seatsState)
        assertEquals(425.0, trips[0].fareEgp!!, 0.001)
        assertEquals("2026-12-13T00:00:00", trips[0].departAt)
        assertEquals(0, trips[1].seatsLeft)
        assertEquals(SeatsState.SOLD_OUT, trips[1].seatsState)
        assertNull(trips[0].seatsTotal) // capacity not published: never invented
    }

    @Test
    fun highJetRouteMappingHonest() {
        // Verified live 2026-12-17: routes 3 and 6 both run Cairo->Hurghada
        // (00:00 and 14:00), route 1 is the reverse.
        assertEquals(listOf("3", "6"), HighJetRoutes.routeIdsFor("القاهرة", "الغردقة"))
        assertEquals(listOf("1"), HighJetRoutes.routeIdsFor("الغردقة", "القاهرة"))
        assertEquals("3", HighJetRoutes.routeIdFor("القاهرة", "الغردقة"))
        assertNull(HighJetRoutes.routeIdFor("القاهرة", "الأقصر"))
        assertTrue(HighJetRoutes.routeIdsFor("القاهرة", "الأقصر").isEmpty())
        assertTrue(HighJetLiveEndpoints.tripsUrl("3", date).contains("route_id=3"))
    }

    @Test
    fun highJetSourceResolvesNamesNeverSendsCityAsRouteId() = runBlocking {
        // The board passes picker city names; a name in route_id is ignored
        // by their server and answers every trip that day, so the source
        // must resolve verified ids itself and ask each route.
        val asked = ArrayList<String>()
        val source = HighJetLiveSeatsSource(
            getJson = { url ->
                asked += url
                if (url.contains("route_id=6")) mapOf(
                    "data" to listOf(
                        mapOf(
                            "id" to 639.0, "trip_name" to "C - H - 2 PM",
                            "trip_date" to "2026-12-13T00:00:00.000000Z",
                            "departure_time" to "14:00:00", "arrival_time" to "20:00:00",
                            "base_price" to 425.0, "available_seats" to 45.0, "status" to "scheduled",
                        ),
                    ),
                ) else highJetPayload()
            },
            fromName = { "القاهرة" },
            toName = { "الغردقة" },
        )
        val trips = source.fetch("القاهرة", "الغردقة", date)!!
        assertEquals(2, asked.size)
        assertTrue(asked.all { it.contains("route_id=3") || it.contains("route_id=6") })
        assertEquals(3, trips.size) // 00:00 + 08:00 from route 3, 14:00 from route 6
        assertEquals("2026-12-13T14:00:00", trips.last().departAt)

        // Unmapped pair: no request at all, empty answer, never another route's buses.
        val unmapped = HighJetLiveSeatsSource(
            getJson = { fail("unmapped pair must not request"); null },
            fromName = { "القاهرة" },
            toName = { "الأقصر" },
        )
        assertTrue(unmapped.fetch("القاهرة", "الأقصر", date)!!.isEmpty())
    }

    // ── White Bus fixtures: verified page fragments 2026-12-11 ──
    private val page = """
        <meta name="csrf-token" content="tok123">
        <script>livewireScriptConfig = {"csrf":"tok123","uri":"https:\/\/whitebusegypt.com\/livewire-38be3c52\/update"}</script>
        <div wire:snapshot="{&quot;data&quot;:{&quot;fromStation&quot;:null,&quot;toStation&quot;:null,&quot;date&quot;:null,&quot;tripType&quot;:&quot;one_way&quot;},&quot;memo&quot;:{&quot;name&quot;:&quot;trip-search&quot;},&quot;checksum&quot;:&quot;abc&quot;}">
        <select wire:model="fromStation"><option value="">اختر المحطة</option>
        <option value="35">الأقصر</option><option value="29">رمسيس</option></select>
        <select wire:model="toStation"><option value="35">الأقصر</option></select>
        <form wire:submit="search"></form></div>
    """.trimIndent()

    @Test
    fun whiteBusPageParsing() {
        assertEquals("tok123", WhiteBusLiveNormalizers.csrfToken(page))
        val snap = WhiteBusLiveNormalizers.snapshot(page)!!
        assertTrue(snap.contains("\"trip-search\""))
        val stations = WhiteBusLiveNormalizers.parseStations(page)
        assertEquals(2, stations.size)
        assertEquals("35", WhiteBusLiveNormalizers.stationForPickerName(stations, "الأقصر")?.id)
        assertNull(WhiteBusLiveNormalizers.stationForPickerName(stations, "الغردقة"))
        val body = WhiteBusLiveNormalizers.updateBody(snap, "29", "35", date)
        assertTrue(body.contains("\"method\":\"search\""))
        assertTrue(body.contains("\"fromStation\":29"))
        assertTrue(body.contains("\"date\":\"2026-12-13\""))
    }

    @Test
    fun whiteBusSeatsExtraction() {
        val html = "<div>القيام 07:30 — 12 seats left</div><div>القيام 22:00 — 0 seats left</div>"
        val trips = WhiteBusLiveNormalizers.parseSeatsHtml(html, date, "رمسيس", "الأقصر")
        assertEquals(2, trips.size)
        assertEquals(12, trips[0].seatsLeft)
        assertEquals("2026-12-13T07:30:00", trips[0].departAt)
        assertEquals(SeatsState.SOLD_OUT, trips[1].seatsState)
        assertTrue(WhiteBusLiveNormalizers.parseSeatsHtml("<div>لا رحلات</div>", date, "أ", "ب").isEmpty())
    }

    @Test
    fun whiteBusSelfCacheAndShapeBlock() = runBlocking {
        var posts = 0
        val http = object : WhiteBusHttp {
            override suspend fun getText(url: String) = page
            override suspend fun postLivewire(url: String, csrf: String, bodyJson: String): String {
                posts++
                return "<div>07:30 — 5 seats left</div>"
            }
        }
        var clock = Instant.parse("2026-12-11T20:00:00Z")
        val src = WhiteBusLiveSeatsSource(http, now = { clock })
        assertEquals(1, src.fetch("29", "35", date)!!.size)
        clock = clock.plusSeconds(30 * 60)
        src.fetch("29", "35", date)
        assertEquals(1, posts) // 45m self-cache: no second two-request search
        clock = clock.plusSeconds(20 * 60)
        src.fetch("29", "35", date)
        assertEquals(2, posts)

        // A page without the published update URI is a shape change, not an empty answer: without it there is no
        // address to post the search to at all.
        val pageWithoutUri = page.replace(Regex("<script>[\\s\\S]*?</script>"), "")
        val noUri = WhiteBusLiveSeatsSource(object : WhiteBusHttp {
            override suspend fun getText(url: String) = pageWithoutUri
            override suspend fun postLivewire(url: String, csrf: String, bodyJson: String): String? = null
        })
        try {
            noUri.fetch("29", "35", date)
            fail("a page with no update URI must raise blocked")
        } catch (e: LiveSeatsBlockedException) {
            // expected
        }

        val broken = WhiteBusLiveSeatsSource(object : WhiteBusHttp {
            override suspend fun getText(url: String) = "<html>changed</html>"
            override suspend fun postLivewire(url: String, csrf: String, bodyJson: String) = null
        })
        try {
            broken.fetch("29", "35", date)
            fail("shape change must raise blocked")
        } catch (e: LiveSeatsBlockedException) {
            // expected: breaker stops us, engine serves stale/link
        }
    }
}
