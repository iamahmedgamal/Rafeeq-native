package eg.rafeeq.app.nav

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices

/** Navigation handed to every lane. `push` opens a sub-screen of the current lane (route id is lane-defined), `back` pops. */
interface Nav {
    fun open(tab: String, route: String? = null); fun push(route: String); fun back(); val canGoBack: Boolean

    /**
     * True on a bottom-bar tab's own root (services / transit / worship / profile with no
     * sub-route). The header draws no back control there (P3 item 19): the tab bar is the way
     * out, and a chevron that only returns home read as a door into the section. A lane opened
     * from home (products, vault, …) is not a tab root and keeps its back arrow. Default false
     * so a fake Nav in a preview keeps the old behaviour.
     */
    val atTabRoot: Boolean get() = false
}

/** A lane exposes one entry. The registry below is the only shared file lanes plug into, and it is filled once by the foundation. */
interface LaneEntry {
    val tabId: String
    /** `route` is null for the lane root, otherwise a lane-defined sub-route. */
    @Composable fun Content(services: AppServices, nav: Nav, route: String?)
}

/**
 * The only tab ids navigation may land on. Targets that arrive as data — a
 * dashboard live-banner target, an inbox row's targetTab, a widget route —
 * are checked against this list before they can open anything, so a stale or
 * invented id («suggest», «ask», the removed «family») can never
 * strand the user on a stub screen. «cards» is present: its lane is the real
 * «بطاقة اليوم» screen now. Lane-internal sub-routes go through [Nav.push] and are not
 * tab ids, so they are not listed here.
 */
/**
 * راوت البحث الموحّد داخل تاب المواصلات (أحمد، ٢١ ديسمبر ٢٠٢٦). مش تاب ومش هدف [Nav.open]:
 * بيتفتح بـ[nav.push] جوه تاب «المواصلات»، والرجوع بيرجّع القسم اللي جاي منه المستخدم.
 */
const val UNIFIED_TRANSPORT_ROUTE: String = "unified-transport"

object NavTargets {
    /** Every destination [Nav.open] may land on: the tabs, the lane roots, the inbox. */
    val allowed: Set<String> = setOf(
        "home", "services", "transit", "worship", "profile",
        "community", "vault", "expenses", "products", "schools",
        "offices", "bills", "goals", "abroad", "inbox", "perms", "cards", "emergency",
    )

    /** Dashboard banner targets: real sections only, never the inbox or the permissions intro. */
    val banner: Set<String> = allowed - setOf("home", "inbox", "perms")

    /** Inbox/notification targets: a section or the account, never the permissions intro. */
    val inbox: Set<String> = allowed - setOf("perms")

    fun isAllowed(tab: String): Boolean = tab in allowed
}

object Routes {
    /** tab id to entry. Lanes replace their stub by editing ONLY their own file under lanes/ (the entry class name stays). */
    val entries: Map<String, LaneEntry> by lazy {
        listOf<LaneEntry>(
            eg.rafeeq.app.lanes.ServicesLane, eg.rafeeq.app.lanes.TransitLane, eg.rafeeq.app.lanes.WorshipLane,
            eg.rafeeq.app.lanes.ProfileLane,
            eg.rafeeq.app.lanes.CommunityLane, eg.rafeeq.app.lanes.VaultLane, eg.rafeeq.app.lanes.ExpensesLane,
            eg.rafeeq.app.lanes.ProductsLane, eg.rafeeq.app.lanes.SchoolsLane, eg.rafeeq.app.lanes.OfficesLane, eg.rafeeq.app.lanes.BillsLane,
            eg.rafeeq.app.lanes.GoalsLane, eg.rafeeq.app.lanes.AbroadLane,
            eg.rafeeq.app.lanes.CardsLane, eg.rafeeq.app.lanes.PermsLane, eg.rafeeq.app.lanes.EmergencyLane,
        ).associateBy { it.tabId }
    }
}
