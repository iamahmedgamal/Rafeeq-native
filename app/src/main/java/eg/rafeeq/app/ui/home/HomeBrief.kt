package eg.rafeeq.app.ui.home

import eg.rafeeq.app.expenses.BudgetTotals
import eg.rafeeq.app.expenses.ui.MonthlyBudgetLimit
import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.storage.HomeLayout
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.worship.WirdResumeReader
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Only scheduled records are described as upcoming. A saved route has no departure time. */
internal object HomeBrief {
    private val cairo = ZoneId.of("Africa/Cairo")

    fun budgetPercent(spent: Double?, limit: Double?): Int? {
        if (spent == null || limit == null || !spent.isFinite() || !limit.isFinite() || limit <= 0 || spent < 0) return null
        return (spent / limit * 100).toInt().takeIf { it >= 80 }
    }

    private fun remaining(at: Long, now: Long, english: Boolean): String {
        val minutes = (at - now + 59_999L) / 60_000L
        val hours = minutes / 60L
        val rest = minutes % 60L
        return if (hours > 0) english.homeText("بعد $hours س و$rest د", "in ${hours}h ${rest}m")
        else english.homeText("بعد $rest د", "in ${rest}m")
    }

    fun trip(raw: String?, now: Instant, english: Boolean): HomeLink? {
        val list = runCatching { JSONArray(raw ?: return null) }.getOrNull() ?: return null
        val ms = now.toEpochMilli()
        val pair = (0 until list.length()).mapNotNull { i ->
            val row = list.optJSONObject(i) ?: return@mapNotNull null
            val at = row.optLong("atMillis").takeIf { it > 0L }
                ?: runCatching { Instant.parse(row.optString("date")).toEpochMilli() }.getOrNull()
                ?: return@mapNotNull null
            if (at <= ms || at > ms + 48 * 3_600_000L) null else row to at
        }.minByOrNull { it.second } ?: return null
        val train = pair.first.optString("type") == "train"
        val name = (pair.first.opt("name") as? String)?.trim()?.take(64)?.takeIf { it.isNotBlank() }
            ?: english.homeText("رحلتك", "Your trip")
        return HomeLink(name + " · " + remaining(pair.second, ms, english),
            if (train) "transit:trains" else "transit")
    }

    fun reminders(raw: String?, now: Instant, english: Boolean): HomeLink? {
        val reg = runCatching { JSONObject(raw ?: return null) }.getOrNull() ?: return null
        val ms = now.toEpochMilli()
        val next = reg.keys().asSequence().mapNotNull { id ->
            if (!Regex("[a-z0-9-]{1,70}").matches(id)) return@mapNotNull null
            val stamp = reg.optJSONObject(id)?.optLong("at") ?: return@mapNotNull null
            if (stamp <= ms || stamp > ms + 7 * 86_400_000L) null else id to stamp
        }.minByOrNull { it.second } ?: return null
        val day = Instant.ofEpochMilli(next.second).atZone(cairo).toLocalDate()
        val title = when (next.first) {
            "id-card" -> english.homeText("تذكير البطاقة", "National ID reminder")
            "passport" -> english.homeText("تذكير الباسبور", "Passport reminder")
            else -> english.homeText("تذكير بخصوص ورقك", "Paperwork reminder")
        }
        return HomeLink("$title · ${day.dayOfMonth}/${day.monthValue}", "service:" + next.first)
    }

    fun local(store: KeyValueStore, now: Instant, english: Boolean, spent: Double?,
              layout: HomeLayout, disabled: Set<String>): List<HomeLink> {
        if (!layout.visible("today")) return emptyList()
        fun enabled(id: String) = id !in disabled && layout.visible(id)
        val day = now.atZone(cairo).toLocalDate()
        return buildList {
            if (enabled("transit")) trip(store.get("rfq_trips"), now, english)?.let { add(it) }
            if (enabled("services")) reminders(store.get("rfq_service_reminders"), now, english)?.let { add(it) }
            if (enabled("expenses")) {
                val limit = BudgetTotals.positiveEditableAmount(BudgetTotals.editableStoredAmount(store.get(MonthlyBudgetLimit.KEY)))
                budgetPercent(spent, limit)?.let {
                    add(HomeLink(english.homeText("صرفت $it% من ميزانيتك", "You've used $it% of your budget"), "expenses"))
                }
            }
            if (enabled("goals")) {
                val count = GoalsStore.read(store.get(GoalsStore.KEY), store.get(GoalsStore.DELETED_KEY))
                    .count { !it.done && GoalsStore.dueDay(it.due)?.let { due -> ChronoUnit.DAYS.between(day, due) in 0L..2L } == true }
                if (count > 0) add(HomeLink(english.homeText("أهداف ميعادها قرب · $count", "Goals due soon · $count"), "goals"))
            }
            if (enabled("worship")) {
                val resume = runCatching { WirdResumeReader.readWirdResume(KvWorship(store), now) }.getOrNull()
                if (resume != null && resume.page in 1..604 &&
                    (resume.at <= 0 || Instant.ofEpochMilli(resume.at).atZone(cairo).toLocalDate() < day)) {
                    add(HomeLink(english.homeText("كمّل من صفحة ${resume.page}", "Continue on page ${resume.page}"), "worship:resume"))
                }
            }
        }
    }
}
