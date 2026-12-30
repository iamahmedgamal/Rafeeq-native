package eg.rafeeq.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.home.HomeScreen
import eg.rafeeq.app.ui.home.NextTrip
import eg.rafeeq.app.ui.home.TodayRows
import eg.rafeeq.app.ui.home.homeCards
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/**
 * The Google Play screenshots for the «الأفق» release (30 Dec 2026): one phone-sized frame per section, on a fixed
 * clock so the countdown and the arc read the same every run. Sample data lives in this test only.
 */
class HorizonPlayShotTest {
    // Full resolution, not Paparazzi's 1000px golden: these files go to the store listing as they are.
    // Built by reflection: the test classpath is android.jar, which carries no java.awt.image, so the handler's
    // BufferedImage cannot be named here; the JVM that runs the test has it.
    private fun fullSize(): app.cash.paparazzi.SnapshotHandler {
        val loader = javaClass.classLoader
        val frameIface = Class.forName("app.cash.paparazzi.SnapshotHandler\$FrameHandler")
        val imageIo = Class.forName("javax.imageio.ImageIO")
        val renderedImage = Class.forName("java.awt.image.RenderedImage")
        val write = imageIo.getMethod("write", renderedImage, String::class.java, java.io.File::class.java)
        return java.lang.reflect.Proxy.newProxyInstance(loader, arrayOf(app.cash.paparazzi.SnapshotHandler::class.java)) { _, m, args ->
            if (m.name != "newFrameHandler") return@newProxyInstance null
            val snap = args!![0] as app.cash.paparazzi.Snapshot
            java.lang.reflect.Proxy.newProxyInstance(loader, arrayOf(frameIface)) { _, fm, fargs ->
                if (fm.name == "handle") {
                    val dir = java.io.File("build/play-shots").apply { mkdirs() }
                    write.invoke(null, fargs!![0], "png", java.io.File(dir, "${snap.name}.png"))
                }
                null
            }
        } as app.cash.paparazzi.SnapshotHandler
    }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2340, density = Density.create(420)),
        snapshotHandler = fullSize(), useDeviceResolution = true)

    private val at = Instant.parse("2026-12-30T14:12:00Z") // 16:12 in Cairo, 53 minutes before Maghrib
    private val day = eg.rafeeq.app.worship.PrayerDay("2026-12-30", "Africa/Cairo", mapOf(
        "Fajr" to "05:16", "Sunrise" to "06:48", "Dhuhr" to "11:56", "Asr" to "14:45", "Maghrib" to "17:05", "Isha" to "18:27"), hijri = "21-07-1448")

    private fun frame(name: String, dark: Boolean = true, page: Boolean = true, c: @Composable () -> Unit) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                if (page) Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { c() } else c()
            }
        }
    }

    @Test fun home() = frame("play_1_home", page = false) {
        HomeScreen(homeCards(false), prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(day, null, at),
            prayerPlace = "القاهرة", expensesToday = "4,350 ج.م", now = java.util.Date.from(at),
            todayRows = TodayRows(trip = NextTrip("تجديد جواز السفر"), expiring = "رخصة القيادة" to 12L),
            prayerClock = { at.toEpochMilli() })
    }

    @Test fun homeLight() = frame("play_1b_home_light", dark = false, page = false) {
        HomeScreen(homeCards(false), prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(day, null, at),
            prayerPlace = "القاهرة", expensesToday = "4,350 ج.م", now = java.util.Date.from(at),
            todayRows = TodayRows(trip = NextTrip("تجديد جواز السفر"), expiring = "رخصة القيادة" to 12L),
            prayerClock = { at.toEpochMilli() })
    }

    @Test fun prayers() = frame("play_2_prayers") {
        val snap = "{\"dateKey\":\"2026-12-30\",\"timezone\":\"Africa/Cairo\",\"timings\":{\"Fajr\":\"05:16\",\"Sunrise\":\"06:48\"," +
            "\"Dhuhr\":\"11:56\",\"Asr\":\"14:45\",\"Maghrib\":\"17:05\",\"Isha\":\"18:27\"},\"hijri\":\"21-07-1448\"," +
            "\"dateReadable\":\"30 ديسمبر 2026\",\"gov\":\"القاهرة\",\"method\":{\"id\":5,\"name\":\"الهيئة المصرية العامة للمساحة\"}}"
        val log = "{\"2026-12-30\":{\"Fajr\":true,\"Dhuhr\":true,\"Asr\":true}}"
        eg.rafeeq.app.worship.ui.PrayersScreen(AppServices(clock = { at }, store = MemoryStore(mapOf(
            eg.rafeeq.app.worship.ui.WorshipCache.SNAPSHOT_KEY to snap, eg.rafeeq.app.worship.ui.WorshipCache.PRAYER_LOG_KEY to log))))
    }

    private fun trip(n: Int, op: String, opAr: String, cls: String, dep: Pair<Int, Int>, arr: Pair<Int, Int>, mins: Int, fare: Double, seats: Int) =
        eg.rafeeq.app.transit.unified.UnifiedDeparture(
            id = "$n", operatorId = op, operatorNameAr = opAr, mode = eg.rafeeq.app.transit.unified.UnifiedMode.BUS,
            fromName = "القاهرة - التحرير", toName = "الإسكندرية - سيدي جابر",
            departure = java.time.LocalDateTime.of(2026, 12, 31, dep.first, dep.second), arrival = java.time.LocalDateTime.of(2026, 12, 31, arr.first, arr.second),
            durationMinutes = mins, fareEgp = fare, fareIsStartingPrice = false,
            seats = eg.rafeeq.app.transit.unified.UnifiedSeats.Count(seats),
            booking = eg.rafeeq.app.transit.unified.UnifiedBooking("https://example.com", eg.rafeeq.app.transit.unified.UnifiedBooking.Kind.BOOK),
            origin = eg.rafeeq.app.transit.unified.DepartureOrigin.LIVE,
            payload = eg.rafeeq.app.transit.unified.UnifiedTripPayload.Coach(eg.rafeeq.app.transit.bus.BusTrip(id = "s:$n", operator = op, className = cls,
                fromName = "القاهرة - التحرير", toName = "الإسكندرية - سيدي جابر", bookable = true, fareEgp = fare), "a", "b"),
            readAt = null, sourceUrl = null,
        )

    @Test fun transit() = frame("play_3_transit") {
        eg.rafeeq.app.ui.kit.HorizonSectionTitle("رحلات بكرة للإسكندرية")
        eg.rafeeq.app.transit.ui.UnifiedDepartureCard(trip(1, "gobus", "جو باص", "إيليت", 7 to 30, 10 to 15, 165, 285.0, 12), commercialExpired = false)
        eg.rafeeq.app.transit.ui.UnifiedDepartureCard(trip(2, "superjet", "سوبر جيت", "VIP", 9 to 0, 11 to 50, 170, 260.0, 6), commercialExpired = false)
    }

    @Test fun vault() = frame("play_4_vault") {
        eg.rafeeq.app.ui.kit.HorizonSectionTitle("مستنداتك")
        eg.rafeeq.app.vault.ui.VaultWalletFace("بطاقتي", "بطاقة الرقم القومي (وجه وظهر)", 2, "2031-05-10", "10/05/2031")
        eg.rafeeq.app.vault.ui.VaultWalletFace("جواز السفر", "جواز السفر", 1, "2027-01-11", null)
        eg.rafeeq.app.vault.ui.VaultWalletFace("رخصة العربية", "رخصة القيادة", 2, "2028-04-01", "01/04/2028")
        eg.rafeeq.app.vault.ui.VaultWalletFace("شهادة الميلاد", "شهادة الميلاد", 1, null, null)
    }

    @Test fun papers() = frame("play_5_papers") {
        val svc = eg.rafeeq.app.services.GovernmentService(
            id = "sample-passport", name = "تجديد جواز السفر", source = "مصلحة الجوازات", sourceTitle = "", sourceUrl = "",
            checkedAt = "", online = "", office = "", fees = emptyList(), note = "",
            steps = listOf("احجز ميعاد أو روح أقرب مكتب جوازات", "قدّم الورق وادفع الرسوم", "استلم الجواز في الميعاد اللي هيتقالك عليه"),
            documents = listOf("البطاقة الشخصية سارية", "الجواز القديم", "صورتين 4×6 خلفية بيضاء", "إثبات المهنة"),
        )
        val have = svc.documents.take(2).associate { eg.rafeeq.app.services.ui.docKey(svc.id, null, it) to true }
        eg.rafeeq.app.services.ui.ChecklistCard(svc, AppServices(), eg.rafeeq.app.nav.NavState(), have, null, true, {}, { _, _ -> }, {})
    }

    @Test fun expenses() = frame("play_6_expenses", page = false) {
        val kv = eg.rafeeq.app.lanes.KvExpenses(MemoryStore())
        eg.rafeeq.app.expenses.ExpensesLog.saveExpenses(listOf(
            eg.rafeeq.app.expenses.ExpensesLog.Expense("e1", 180.0, "food", "غدا بره", "2026-12-27", 1766829600L),
            eg.rafeeq.app.expenses.ExpensesLog.Expense("e2", 45.0, "transport", "مترو", "2026-12-28", 1766916000L),
            eg.rafeeq.app.expenses.ExpensesLog.Expense("e3", 1200.0, "home", "فاتورة الكهرباء", "2026-12-29", 1767002400L),
            eg.rafeeq.app.expenses.ExpensesLog.Expense("e4", 150.0, "transport", "بنزين", "2026-12-30", 1767088800L),
            eg.rafeeq.app.expenses.ExpensesLog.Expense("e5", 2775.0, "home", "السوبرماركت", "2026-12-15", 1765792800L),
        ), kv)
        kv.set("rfq_monthly_budget_limit", "6000")
        eg.rafeeq.app.expenses.ui.ExpensesScreen(AppServices(store = kv, clock = { at }), eg.rafeeq.app.nav.NavState())
    }

    @Test fun product() = frame("play_7_product") {
        eg.rafeeq.app.products.ui.ScanResultScreen(
            eg.rafeeq.app.products.ScanFacts(code = "6220000000000", productName = "شاي أسود ناعم", category = "مشروبات ساخنة",
                listed = false, verifiedAt = "2026-12-20", verdictBasis = "decision",
                alternatives = emptyList()),
            onBack = {}, onScanAgain = {})
    }
}
