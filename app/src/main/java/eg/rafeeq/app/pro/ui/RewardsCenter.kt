@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.ProTravelChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Port of components/RewardsCenter.jsx: a collapsed section on the profile that shows the signed-in member's
 * points balance, the visible leaderboard and the rewards store. Every action goes to the existing backend
 * (`/api/community` with action points_store / points_board / points_visibility / points_redeem), never Firestore.
 *
 * PLACEHOLDER: [NoRewardsApi] is the default until the backend client is wired, so a real run shows the legacy
 * load-failure state and its retry. The cosmetic preview beside a store row (AvatarSvg / utils/cosmetics) is not
 * ported; only the row's own title, duration and cost are drawn.
 */
data class Reward(val id: String, val kind: String, val target: String, val title: String, val titleEn: String, val days: Int, val cost: Int, val minXp: Int, val revision: String = "")

data class RewardsStore(val balance: Int, val xp: Int, val visible: Boolean, val rewards: List<Reward>)

data class BoardRow(val name: String, val xp: Int)
data class BoardPage(val rows: List<BoardRow>, val next: String?)

sealed interface RewardsResult<out T> {
    data class Ok<T>(val value: T) : RewardsResult<T>
    data class Err(val message: String, val code: String = "") : RewardsResult<Nothing>
}

/** The backend seam. Actions mirror RewardsCenter.jsx exactly. */
interface RewardsApi {
    suspend fun store(): RewardsResult<RewardsStore>
    suspend fun board(period: String, cursor: String? = null): RewardsResult<BoardPage>
    suspend fun setVisible(visible: Boolean): RewardsResult<Unit>
    suspend fun redeem(rewardId: String, requestId: String, expectedCost: Int, expectedRevision: String): RewardsResult<Unit>
}

/** runCatching would swallow CancellationException and let a stale period's
 *  error paint over the new one; cancellation always propagates here. */
private suspend fun <T> rewardsCall(error: String, block: suspend () -> RewardsResult<T>): RewardsResult<T> =
    try { block() }
    catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (e: Exception) { RewardsResult.Err(error) }

/** Server title in the reader's language: titleEn was carried and never shown. */
private fun rewardTitle(row: Reward): String =
    if (eg.rafeeq.app.i18n.Strings.lang == "en" && row.titleEn.isNotBlank()) row.titleEn else row.title

object NoRewardsApi : RewardsApi {
    private val FAIL: String get() = ProTravelChrome.tr("تعذر تحميل رصيدك والمكافآت. أعد التحميل قبل أي استبدال.")
    override suspend fun store(): RewardsResult<RewardsStore> = RewardsResult.Err(FAIL)
    override suspend fun board(period: String, cursor: String?): RewardsResult<BoardPage> = RewardsResult.Err(FAIL)
    override suspend fun setVisible(visible: Boolean): RewardsResult<Unit> = RewardsResult.Err(FAIL)
    override suspend fun redeem(rewardId: String, requestId: String, expectedCost: Int, expectedRevision: String): RewardsResult<Unit> = RewardsResult.Err(FAIL)
}

@Composable
fun RewardsCenter(
    authorized: Boolean,
    modifier: Modifier = Modifier,
    api: RewardsApi = NoRewardsApi,
    startOpened: Boolean = false,
    initialStore: RewardsStore? = null,
    initialBoard: List<BoardRow>? = null,
    initialError: Boolean = false,
    initialMessage: String = "",
    // Dashboard-published catalog from the remote-config pack: display-only
    // fallback when the server store cannot load. Balances/redeem stay
    // server-authoritative; nothing here can be redeemed offline.
    fallbackCatalog: List<Reward> = emptyList(),
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    val ink = if (dark) Color.White else p.nile
    val muted = p.muted
    val paper = if (dark) p.night else p.paper
    val line = if (dark) p.nightLine else p.hairlineSoft
    val brand = if (dark) p.mint else p.brand
    var opened by remember { mutableStateOf(startOpened) }
    var view by remember { mutableStateOf("board") }
    var period by remember { mutableStateOf("month") }
    var data by remember { mutableStateOf(initialStore) }
    var storeError by remember { mutableStateOf(initialError) }
    var board by remember { mutableStateOf(initialBoard?.let { BoardPage(it, null) }) }
    var boardBusy by remember { mutableStateOf(false) }
    var boardAttempt by remember { mutableStateOf(0) }
    var pageCursor by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf(initialMessage) }
    var busy by remember { mutableStateOf(false) }
    var storeAttempt by remember { mutableStateOf(0) }
    var confirmRedeem by remember { mutableStateOf<Reward?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(opened, authorized, storeAttempt) {
        if (!opened || !authorized) return@LaunchedEffect
        data = null; storeError = false
        when (val r = rewardsCall(ProTravelChrome.tr("تعذر تحميل رصيدك والمكافآت.")) { api.store() }) {
            is RewardsResult.Ok -> data = r.value
            is RewardsResult.Err -> storeError = true
        }
    }
    LaunchedEffect(opened, authorized, view, period, boardAttempt) {
        if (!opened || !authorized || view != "board") return@LaunchedEffect
        val cursor = pageCursor
        boardBusy = true
        try {
            when (val r = rewardsCall(ProTravelChrome.tr("تعذر تحميل الترتيب.")) { api.board(period, cursor) }) {
                is RewardsResult.Ok -> board = BoardPage(if (cursor == null) r.value.rows else board?.rows.orEmpty() + r.value.rows, r.value.next)
                is RewardsResult.Err -> message = r.message
            }
        } finally { boardBusy = false }
        pageCursor = null
    }

    val submitGuard = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var redeemRequest by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    // onOk runs only on a definitive answer from the server, which is what lets the redeem id below be reused
    // across retries and then released (main, 24 Dec).
    fun submit(f: suspend () -> RewardsResult<Unit>, refresh: Boolean = true, onOk: () -> Unit = {}) {
        if (busy || !submitGuard.compareAndSet(false, true)) return
        busy = true; message = ""
        scope.launch {
          try {
            val out = rewardsCall(ProTravelChrome.tr("تعذر إتمام العملية. جرّب تاني.")) { f() }
            val refreshQuote = out is RewardsResult.Err && out.code in setOf("reward_quote_changed", "reward_quote_required")
            if (refreshQuote) redeemRequest = null
            if ((out is RewardsResult.Ok && refresh) || refreshQuote) {
                when (val latest = rewardsCall(ProTravelChrome.tr("تعذر تحميل رصيدك والمكافآت.")) { api.store() }) {
                    is RewardsResult.Ok -> { data = latest.value; storeError = false; if (latest.value.rewards.isEmpty()) view = "board" }
                    is RewardsResult.Err -> { data = null; storeError = true }
                }
            }
            if (out is RewardsResult.Ok) onOk()
            message = if (out is RewardsResult.Ok) ProTravelChrome.tr("تم الحفظ.") else (out as RewardsResult.Err).message
          } finally {
            busy = false
            submitGuard.set(false)
          }
        }
    }

    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(RafeeqRadius.row), color = eg.rafeeq.app.ui.theme.rafeeqCard(), border = BorderStroke(1.dp, line)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { opened = !opened }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.rf_account_trophy), null, Modifier.size(16.dp), tint = brand)
                }
                Text(ProTravelChrome.tr("المكافآت وترتيب المساهمين"), Modifier.weight(1f), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                Icon(painterResource(R.drawable.rf_chevron_down), null, Modifier.size(16.dp).rotate(if (opened) 180f else 0f), tint = ink)
            }
            if (opened) {
                if (!authorized) {
                    Text(ProTravelChrome.tr("سجّل دخول بجوجل عشان تتابع نقاطك."), fontSize = RafeeqType.body, color = ink)
                } else {
                    if (storeError) {
                        Text(ProTravelChrome.tr("تعذر تحميل رصيدك والمكافآت. أعد التحميل قبل أي استبدال."), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = ink)
                        Btn(ProTravelChrome.tr("إعادة التحميل"), brand, ink, false) { storeAttempt += 1 }
                        if (fallbackCatalog.isNotEmpty()) {
                            Text(ProTravelChrome.tr("كتالوج المكافآت المنشور (للعرض بس لحد ما الاتصال يرجع):"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                            fallbackCatalog.forEach { row ->
                                Surface(shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), color = paper) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                        Text(rewardTitle(row), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                                        Text(ProTravelChrome.tr("{days} يوم · {cost} نقطة", mapOf("days" to row.days, "cost" to row.cost)), fontSize = RafeeqType.caption, color = muted)
                                    }
                                }
                            }
                        }
                    } else if (data == null) {
                        Text(ProTravelChrome.tr("جارٍ تحميل رصيدك والمكافآت…"), fontSize = RafeeqType.body, color = muted)
                    }
                    data?.let { d ->
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Stat(ProTravelChrome.tr("رصيد المكافآت"), d.balance.toString(), paper, ink, muted, Modifier.weight(1f))
                            Stat(ProTravelChrome.tr("السمعة"), d.xp.toString(), paper, ink, muted, Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            eg.rafeeq.app.ui.kit.RfCheckbox(d.visible, onCheckedChange = { v -> submit({ api.setVisible(v) }) }, enabled = !busy)
                            Text(ProTravelChrome.tr("إظهار اسم المستخدم في الترتيب"), Modifier.weight(1f), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = ink)
                        }
                        if (d.rewards.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Btn(ProTravelChrome.tr("الترتيب"), brand, ink, view == "board") { message = ""; view = "board" }
                                Btn(ProTravelChrome.tr("المتجر"), brand, ink, view == "store") { message = ""; view = "store" }
                            }
                        }
                    }
                    val storeData = data
                    if (view == "store" && storeData != null) {
                        storeData.rewards.forEach { row ->
                            Surface(shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), color = paper) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text(rewardTitle(row), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                                        Text(ProTravelChrome.tr("{days} يوم · {cost} نقطة", mapOf("days" to row.days, "cost" to row.cost)), fontSize = RafeeqType.caption, color = muted)
                                    }
                                    val can = storeData.balance >= row.cost && storeData.xp >= row.minXp && !busy && row.revision.isNotBlank()
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Btn(ProTravelChrome.tr("استبدال"), brand, ink, false, enabled = can) { confirmRedeem = row }
                                        if (!can && !busy) Text(
                                            if (row.revision.isBlank()) ProTravelChrome.tr("حدّث التطبيق أو المتجر قبل الاستبدال.") else if (storeData.balance < row.cost) ProTravelChrome.tr("ناقصك {points} نقطة", mapOf("points" to row.cost - storeData.balance)) else ProTravelChrome.tr("محتاج رصيد سمعة {xp}", mapOf("xp" to row.minXp)),
                                            fontSize = RafeeqType.caption, color = muted,
                                        )
                                    }
                                }
                            }
                        }
                    } else if (view == "store" && message.isEmpty()) {
                        Text(ProTravelChrome.tr("جارٍ تحميل المتجر…"), fontSize = RafeeqType.body, color = muted)
                    }
                    if (view == "board") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Btn(ProTravelChrome.tr("الشهر الحالي"), brand, ink, period == "month") { if (period != "month") { board = null; pageCursor = null; message = ""; period = "month" } }
                            Btn(ProTravelChrome.tr("من البداية"), brand, ink, period == "all") { if (period != "all") { board = null; pageCursor = null; message = ""; period = "all" } }
                        }
                        val rows = board?.rows
                        when {
                            rows == null && message.isEmpty() -> Text(ProTravelChrome.tr("جارٍ تحميل الترتيب…"), fontSize = RafeeqType.body, color = muted)
                            rows.isNullOrEmpty() -> if (message.isEmpty()) Text(ProTravelChrome.tr(if (board?.next != null) "لسه مفيش مساهمين ظاهرين في الجزء ده." else "مفيش مساهمين ظاهرين في الفترة دي."), fontSize = RafeeqType.body, color = muted) else Unit
                            else -> rows.forEachIndexed { i, r ->
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.small)).background(paper).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${i + 1}.", fontSize = RafeeqType.body, color = ink)
                                    Text("@${r.name}", Modifier.weight(1f), fontSize = RafeeqType.body, color = ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr))
                                    Text("· ${r.xp} XP", fontSize = RafeeqType.body, color = muted, style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr))
                                }
                            }
                        }
                        board?.next?.let { next ->
                            Text(ProTravelChrome.tr("الترتيب المعروض جزئي. كمّل لو عايز تشوف مساهمين أكتر."), fontSize = RafeeqType.caption, color = muted)
                            Btn(ProTravelChrome.tr("عرض المزيد من الترتيب"), brand, ink, false, enabled = !boardBusy) {
                                pageCursor = next; message = ""; boardAttempt += 1
                            }
                        }
                        if (board == null && message.isNotEmpty()) Btn(ProTravelChrome.tr("إعادة التحميل"), brand, ink, false, enabled = !boardBusy) {
                            pageCursor = null; message = ""; boardAttempt += 1
                        }
                    }
                }
                confirmRedeem?.let { row ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control)).background(paper).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(ProTravelChrome.tr("متأكد إنك عايز تبدّل {cost} نقطة بـ«{title}»؟", mapOf("cost" to row.cost, "title" to rewardTitle(row))) + (data?.let { " " + ProTravelChrome.tr("رصيدك بعدها {points} نقطة.", mapOf("points" to it.balance - row.cost)) } ?: ""), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = ink)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Btn(ProTravelChrome.tr("استبدال"), brand, ink, true, enabled = !busy) {
                                // The id has to survive a lost reply (main, 24 Dec): when the call succeeds and the
                                // answer never arrives the screen says «تعذر الاتصال», the person taps again, and a
                                // fresh id made that a SECOND redemption off their balance. One id per reward for as
                                // long as the screen is open, released only on a definitive answer.
                                val requestId = redeemRequest?.takeIf { it.first == row.id }?.second
                                    ?: ("redeem-" + row.id + "-" + java.util.UUID.randomUUID().toString())
                                        .also { redeemRequest = row.id to it }
                                confirmRedeem = null
                                submit({ api.redeem(row.id, requestId, row.cost, row.revision) }, onOk = { redeemRequest = null })
                            }
                            Btn(ProTravelChrome.tr("إلغاء"), brand, ink, false) { confirmRedeem = null }
                        }
                    }
                }
                if (message.isNotEmpty()) Text(message, fontSize = RafeeqType.body, color = ink)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, bg: Color, ink: Color, muted: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(RafeeqRadius.control)).background(bg).padding(10.dp)) {
        Text(label, fontSize = RafeeqType.caption, color = muted)
        Text(value, Modifier.padding(top = 4.dp), fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = ink)
    }
}

@Composable
private fun Btn(label: String, brand: Color, ink: Color, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    val bg = if (selected) brand else Color.Transparent
    val fg = if (selected) (if (dark) Color(0xFF06201C) else Color.White) else brand
    Surface(shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), color = bg, border = BorderStroke(1.dp, if (selected) brand else brand.copy(alpha = 0.4f)),
        modifier = Modifier.heightIn(min = 48.dp).clickable(enabled = enabled, onClick = onClick)) {
        Text(label, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (enabled) fg else ink.copy(alpha = 0.4f))
    }
}
