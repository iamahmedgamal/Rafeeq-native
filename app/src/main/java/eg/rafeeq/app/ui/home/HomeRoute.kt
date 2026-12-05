package eg.rafeeq.app.ui.home

import androidx.compose.runtime.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.HomeOrderStore

/** Home with its state read from AppServices.store (same legacy keys). Prayer, weather, exchange and live config have no live source yet, so those parts show their empty state. */
@Composable
fun HomeRoute(services: AppServices, onOpen: (String) -> Unit, onTab: (String) -> Unit) {
    val health = services.flags.healthFeatures
    var order by remember { mutableStateOf(HomeOrderStore.load(services.store)) }
    val now = services.clock()
    val group = remember(order, health) { HomeModel.groups(health, userOrder = order).first() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val stages = remember { try { TodayData.stages(ctx.assets.open("data/vaccine_stages.json").bufferedReader().use { it.readText() }) } catch (e: Exception) { emptyList() } }
    val rows = remember(now.epochSecond / 60) {
        TodayRows(
            vaccine = if (health) TodayData.nextVac(services.store.get("rfq_fam_members"), stages, now) else null,
            med = if (health) TodayData.nextMed(services.store.get("rfq_fam_meds")) else null,
            trip = TodayData.nextTrip(services.store.get("rfq_trips")),
        )
    }
    val expenses = ExpensesLog.expensesWidgetData(KvExpenses(services.store), now)["expMain"]
    val wird = remember(now.epochSecond / 60) {
        eg.rafeeq.app.worship.WirdResumeReader.readWirdResume(eg.rafeeq.app.lanes.KvWorship(services.store), now)
            ?.let { WirdResume(it.page, it.surahName, it.audio?.ayah, it.audio?.page) }
    }
    var askOpen by remember { mutableStateOf(false) }
    var tourStep by remember { mutableStateOf(-1) }
    HomeScreen(
        wird = wird,
        cards = group.cards, groupTitle = group.title, userOrder = order, healthFeatures = health, todayRows = rows,
        expensesThisMonth = expenses ?: "0.00 ج.م", expensesIsPlaceholder = false,
        now = java.util.Date.from(now),
        proBadge = if (services.flags.pro) "عضو مميز" else null,
        unreadInbox = eg.rafeeq.app.inbox.InboxStore.unread(eg.rafeeq.app.inbox.InboxStore.load(services.store), eg.rafeeq.app.inbox.InboxStore.seen(services.store)),
        onSaveOrder = { order = it; HomeOrderStore.save(services.store, it) },
        onOpen = onOpen, onTab = onTab, onAsk = { askOpen = true }, onTour = { tourStep = 0 }, onBell = { onOpen("inbox") }, onSupport = { onOpen("community") },
    )
    if (tourStep >= 0) eg.rafeeq.app.tutorial.TourDialog(tourStep, { tourStep = it }, { eg.rafeeq.app.tutorial.TourData.markDone(services.store); tourStep = -1 })
    if (askOpen) androidx.compose.ui.window.Dialog(onDismissRequest = { askOpen = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        eg.rafeeq.app.assistant.ui.AskRafeeqSheet(
            services = services,
            // The live client: /api/ai with the signed-in user's ID token, or the hashed-IP guest key when signed
            // out. With the offline Http stub every ask comes back empty and the sheet answers from the guide.
            backend = androidx.compose.runtime.remember(services) {
                eg.rafeeq.app.assistant.ui.HttpAiBackend(services.http) { services.auth.idToken() }
            },
            data = eg.rafeeq.app.assistant.AssistantData(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()),
            health = health, onClose = { askOpen = false },
        )
    }
}
