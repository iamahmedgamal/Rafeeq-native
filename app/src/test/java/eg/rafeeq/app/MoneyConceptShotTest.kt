package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.CustomCategories
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/**
 * Proposal only: three concept renders drawn from Dot's money spec (expenses, budget, goals) next to the
 * current screens at the same width and theme. Nothing here ships. The composables below are drawings of the
 * spec rather than a port, and they are named Concept* so nobody mistakes them for the screens.
 */
class MoneyConceptShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1700, density = Density.XHIGH)
    )
    private val day = Instant.parse("2026-12-04T10:00:00Z")

    private fun dark(name: String, c: @Composable () -> Unit) =
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } }
        }

    // ---------- before: the screens as they exist today ----------

    private fun expenses(): AppServices {
        val kv = KvExpenses(MemoryStore())
        ExpensesLog.saveExpenses(
            listOf(
                ExpensesLog.Expense("e1", 180.0, "food", "غدا بره", "2026-12-01", 1764576000L),
                ExpensesLog.Expense("e3", 1200.0, "home", "فاتورة الكهرباء", "2026-12-03", 1764748800L),
                ExpensesLog.Expense("e6", 350.0, "custom_1", "هدية عيد ميلاد", "2026-12-03", 1764749000L)
            ), kv
        )
        kv.set("rfq_monthly_budget_limit", "2000")
        kv.set(CustomCategories.KEY, CustomCategories.write(listOf(CustomCategories.Item("custom_1", "هدايا"))))
        return AppServices(store = kv, clock = { day })
    }

    private fun goals(): AppServices {
        val rows = listOf(
            GoalsStore.Goal("g1", "أخلّص ورق الشقة", "المستندات", "2026-12-20", false, 1764000000L, null),
            GoalsStore.Goal("g3", "أقرأ جزء من القرآن كل يوم", "شخصي", "", true, 1763000000L, 1764600000L)
        )
        return AppServices(
            store = MemoryStore(mapOf(GoalsStore.KEY to Json.write(rows.map { GoalsStore.toJson(it) }))),
            clock = { day }
        )
    }

    @Test fun beforeExpenses() = dark("before_expenses_dark") {
        eg.rafeeq.app.expenses.ui.ExpensesScreen(expenses(), NavState())
    }

    @Test fun beforeGoals() = dark("before_goals_dark") {
        eg.rafeeq.app.goals.ui.GoalsScreen(goals(), NavState())
    }

    @Test fun beforeBudget() = dark("before_budget_dark") {
        eg.rafeeq.app.expenses.ui.BudgetPanel(
            expenses(),
            listOf(
                ExpensesLog.Expense("e1", 180.0, "food", "غدا بره", "2026-12-01", 1764576000L),
                ExpensesLog.Expense("e6", 350.0, "custom_1", "هدية عيد ميلاد", "2026-12-03", 1764749000L)
            ),
            onAdd = {}, onDelete = {}
        )
    }

    // ---------- after: the concept, drawn from the spec ----------

    @Composable private fun Frame(caption: String, content: @Composable ColumnScope.() -> Unit) {
        val p = LocalRafeeq.current
        Column(
            Modifier.fillMaxSize().background(p.night).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(caption, fontSize = 11.sp, color = p.brandLight, fontWeight = FontWeight.Bold)
            content()
        }
    }

    @Composable private fun Card(content: @Composable ColumnScope.() -> Unit) {
        val p = LocalRafeeq.current
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.night2).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content
        )
    }

    @Composable private fun Section(t: String) {
        val p = LocalRafeeq.current
        Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.paper)
    }

    @Composable private fun Primary(t: String) {
        val p = LocalRafeeq.current
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(p.brand),
            contentAlignment = Alignment.Center
        ) { Text(t, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White) }
    }

    @Composable private fun Bar(fraction: Float) {
        val p = LocalRafeeq.current
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.nightLine)) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(p.brandLight))
        }
    }

    @Test fun conceptExpenses() = dark("concept_expenses_dark") {
        val p = LocalRafeeq.current
        Frame("Concept · Expenses · 320dp · dark") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("المصاريف", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.paper, modifier = Modifier.weight(1f))
                Text("ديسمبر 2026", fontSize = 14.sp, color = p.brandLight)
            }
            Card {
                Text("إجمالي المصروفات", fontSize = 14.sp, color = Color(0xFF94A3B8))
                Text(ltr("1,730") + " ج.م", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = p.paper)
                Text("في ديسمبر 2026 · 3 مصروفات", fontSize = 14.sp, color = Color(0xFF94A3B8))
            }
            Primary("سجّل مصروف")
            Section("آخر المصروفات")
            Card {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("فاتورة الكهرباء", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper)
                        Text("البيت · 3 ديسمبر", fontSize = 14.sp, color = Color(0xFF94A3B8))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(ltr("1,200") + " ج.م", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper)
                        Text("تعديل · حذف", fontSize = 14.sp, color = p.brandLight)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("هدية عيد ميلاد", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper)
                        Text("هدايا · 3 ديسمبر", fontSize = 14.sp, color = Color(0xFF94A3B8))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(ltr("350") + " ج.م", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper)
                        Text("تعديل · حذف", fontSize = 14.sp, color = p.brandLight)
                    }
                }
            }
            Section("المصروفات حسب التصنيف")
            Card {
                listOf("البيت" to 1200, "هدايا" to 350, "أكل" to 180).forEach { (name, amount) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, fontSize = 16.sp, color = p.paper, modifier = Modifier.weight(1f))
                        Text(ltr(amount.toString()) + " ج.م", fontSize = 14.sp, color = Color(0xFF94A3B8))
                    }
                    Bar(amount / 1730f)
                }
            }
        }
    }

    @Test fun conceptBudget() = dark("concept_budget_dark") {
        val p = LocalRafeeq.current
        Frame("Concept · Budget · 320dp · dark") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("›", fontSize = 22.sp, color = p.brandLight)
                Text(
                    "ميزانية ديسمبر 2026", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.paper,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                Text("‹", fontSize = 22.sp, color = p.brandLight)
            }
            Card {
                Text("متبقي 270 ج.م", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = p.paper)
                Text("قربت من حد الصرف.", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.warning)
                Text(ltr("صرفت 1,730 من 2,000") + " ج.م", fontSize = 16.sp, color = Color(0xFF94A3B8))
                Bar(0.865f)
            }
            Primary("عدّل الحد")
            Section("الحركات")
            Card {
                listOf("فاتورة الكهرباء" to 1200, "هدية عيد ميلاد" to 350).forEach { (n, a) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(n, fontSize = 16.sp, color = p.paper, modifier = Modifier.weight(1f))
                        Text(ltr(a.toString()) + " ج.م", fontSize = 14.sp, color = Color(0xFF94A3B8))
                    }
                }
            }
            Card {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("فواتير البيت", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper, modifier = Modifier.weight(1f))
                    Text("اعرض", fontSize = 14.sp, color = p.brandLight)
                }
            }
        }
    }

    /** The alternative for goals: one overflow control at the left, the name takes the whole width. */
    @Test fun conceptGoalsOverflow() = dark("concept_goals_overflow_dark") {
        val p = LocalRafeeq.current
        Frame("Concept · Goals (alternative) · 320dp · dark") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("أهدافي", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.paper, modifier = Modifier.weight(1f))
                Text("+ ضيف هدف", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.brandLight)
            }
            Text(ltr("المنجز: 1 من 3"), fontSize = 16.sp, color = Color(0xFF94A3B8))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("الكل" to true, "شغّالة" to false, "خلصت" to false).forEach { (t, on) ->
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (on) p.brand else p.night2)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) { Text(t, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else p.paper) }
                }
            }
            Card {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(24.dp))
                            .border(2.dp, p.brandLight, RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center
                    ) { Text("✓", fontSize = 16.sp, color = p.brandLight) }
                    Column(
                        Modifier.weight(1f).padding(start = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("أخلّص ورق الشقة", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper)
                        Text("المستندات · 20 ديسمبر", fontSize = 14.sp, color = Color(0xFF94A3B8))
                    }
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Text("⋯", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.brandLight)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(p.brand),
                        contentAlignment = Alignment.Center
                    ) { Text("✓", fontSize = 16.sp, color = Color.White) }
                    Column(
                        Modifier.weight(1f).padding(start = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("أقرأ جزء من القرآن كل يوم", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
                        Text("شخصي · مكتمل", fontSize = 14.sp, color = Color(0xFF94A3B8))
                    }
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Text("⋯", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.brandLight)
                    }
                }
            }
            Card {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("الإنجازات", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper, modifier = Modifier.weight(1f))
                    Text("اعرض", fontSize = 14.sp, color = p.brandLight)
                }
            }
        }
    }

    @Test fun conceptGoals() = dark("concept_goals_dark") {
        val p = LocalRafeeq.current
        Frame("Concept · Goals · 320dp · dark") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("أهدافي", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.paper, modifier = Modifier.weight(1f))
                Text("+ ضيف هدف", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.brandLight)
            }
            Text(ltr("المنجز: 1 من 3"), fontSize = 16.sp, color = Color(0xFF94A3B8))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("الكل" to true, "شغّالة" to false, "خلصت" to false).forEach { (t, on) ->
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (on) p.brand else p.night2)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) { Text(t, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else p.paper) }
                }
            }
            Card {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(24.dp))
                            .border(2.dp, p.brandLight, RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center
                    ) { Text("✓", fontSize = 16.sp, color = p.brandLight) }
                    Column(
                        Modifier.weight(1f).padding(start = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("أخلّص ورق الشقة", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper)
                        Text("المستندات · 20 ديسمبر", fontSize = 14.sp, color = Color(0xFF94A3B8))
                    }
                    Text("تعديل · حذف", fontSize = 14.sp, color = p.brandLight)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(p.brand),
                        contentAlignment = Alignment.Center
                    ) { Text("✓", fontSize = 16.sp, color = Color.White) }
                    Column(
                        Modifier.weight(1f).padding(start = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("أقرأ جزء من القرآن كل يوم", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
                        Text("شخصي · مكتمل", fontSize = 14.sp, color = Color(0xFF94A3B8))
                    }
                    Text("تعديل · حذف", fontSize = 14.sp, color = p.brandLight)
                }
            }
            Card {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("الإنجازات", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.paper, modifier = Modifier.weight(1f))
                    Text("اعرض", fontSize = 14.sp, color = p.brandLight)
                }
            }
        }
    }
}
