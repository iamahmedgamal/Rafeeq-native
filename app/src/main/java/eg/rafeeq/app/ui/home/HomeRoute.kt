package eg.rafeeq.app.ui.home

import androidx.compose.runtime.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesStore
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
    val expenses = ExpensesStore.homeMain(services.store.get(ExpensesStore.KEY), services.store.get(ExpensesStore.SETTINGS_KEY), now)
    HomeScreen(
        cards = group.cards, groupTitle = group.title, userOrder = order, healthFeatures = health, todayRows = rows,
        expensesThisMonth = expenses ?: "0.00 ج.م", expensesIsPlaceholder = false,
        now = java.util.Date.from(now),
        onSaveOrder = { order = it; HomeOrderStore.save(services.store, it) },
        onOpen = onOpen, onTab = onTab,
    )
}
