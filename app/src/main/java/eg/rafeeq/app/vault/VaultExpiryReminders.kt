package eg.rafeeq.app.vault

import eg.rafeeq.app.core.DailyNotifier
import eg.rafeeq.app.i18n.VaultChrome
import eg.rafeeq.app.storage.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reminders before a vault document runs out (Ahmed, 29 Dec 2026: «لو حاطط مستندات جوه الخزنة بتاريخ انتهاء، لما
 * تقرّب تنتهي يوصلك إشعار»). An ID card, a passport or a licence in Egypt is renewed in person and takes days, so the
 * person is told a month before, a week before, and on the day, at 10:00 Cairo time.
 *
 * Privacy, because these notifications show on a locked screen: they name the document's kind («جواز السفر») and
 * never its title, number or picture, and the registry kept in plain storage holds only the kind, the date and the
 * alarm ids - the document itself stays sealed in the vault. The registry is what lets the alarms come back after a
 * reboot or a force-stop (ReplanWorker) without the vault being open.
 *
 * Same alarm path as goals and services ([DailyNotifier.scheduleOnce]); its own id band, 46000..50095.
 */
object VaultExpiryReminders {
    const val BASE = 46000
    const val SPAN = 0x1000
    private const val KEY = "rfq_vault_expiry_reminders"
    private val ZONE: ZoneId = ZoneId.of("Africa/Cairo")
    /** Days before the expiry date, and the date itself. */
    val OFFSETS = listOf(30L, 7L, 0L)
    private const val HOUR = 10

    data class Plan(val id: Int, val atMillis: Long, val title: String, val body: String)

    private fun read(store: KeyValueStore): JSONObject =
        runCatching { JSONObject(store.get(KEY) ?: "{}") }.getOrNull() ?: JSONObject()

    private fun write(store: KeyValueStore, reg: JSONObject) = store.set(KEY, reg.toString())

    private fun usedIds(reg: JSONObject): Set<Int> {
        val out = HashSet<Int>()
        for (k in reg.keys()) reg.optJSONObject(k)?.optJSONArray("ids")?.let { a -> for (i in 0 until a.length()) out += a.optInt(i) }
        return out
    }

    /** The notifications one document gets: only the moments still ahead of [nowMs]. Pure, so it is tested. */
    fun plan(kind: String, expiryIso: String, nowMs: Long, ids: List<Int>): List<Plan> {
        val expiry = runCatching { LocalDate.parse(expiryIso) }.getOrNull() ?: return emptyList()
        return OFFSETS.mapIndexedNotNull { i, days ->
            val at = expiry.minusDays(days).atTime(HOUR, 0).atZone(ZONE).toInstant().toEpochMilli()
            if (at <= nowMs || i >= ids.size) return@mapIndexedNotNull null
            val title = when (days) {
                0L -> VaultChrome.tr("{kind} بتنتهي النهارده", mapOf("kind" to kind))
                7L -> VaultChrome.tr("{kind} هتنتهي بعد أسبوع", mapOf("kind" to kind))
                else -> VaultChrome.tr("{kind} هتنتهي بعد شهر", mapOf("kind" to kind))
            }
            Plan(ids[i], at, title, VaultChrome.tr("افتح الخزنة وابدأ التجديد بدري."))
        }
    }

    /** Arms (or re-arms) one document's reminders. A blank expiry cancels them. Safe to call on every save. */
    fun arm(store: KeyValueStore, notifier: DailyNotifier, docId: String, kind: String, expiryIso: String?, nowMs: Long = System.currentTimeMillis()) {
        cancel(store, notifier, docId)
        if (expiryIso.isNullOrBlank()) return
        val reg = read(store)
        val taken = usedIds(reg).toMutableSet()
        val ids = OFFSETS.map {
            var slot = BASE
            while (slot in taken && slot < BASE + SPAN) slot++
            taken += slot; slot
        }
        if (ids.any { it >= BASE + SPAN }) return
        val armed = plan(kind, expiryIso, nowMs, ids).filter { runCatching { notifier.scheduleOnce(it.id, it.atMillis, it.title, it.body) }.getOrDefault(false) }
        if (armed.isEmpty()) return
        reg.put(docId, JSONObject().put("kind", kind).put("expiry", expiryIso).put("ids", JSONArray(ids)))
        write(store, reg)
    }

    fun cancel(store: KeyValueStore, notifier: DailyNotifier, docId: String) {
        val reg = read(store)
        val entry = reg.optJSONObject(docId) ?: return
        entry.optJSONArray("ids")?.let { a -> for (i in 0 until a.length()) runCatching { notifier.cancel(a.optInt(i)) } }
        reg.remove(docId)
        write(store, reg)
    }

    /**
     * «رفيق النهارده» (30 Dec 2026): the document closest to its expiry within [withinDays], as (kind, days left).
     * Read from the same plain registry the alarms use, so it names the kind only and works with the vault locked.
     */
    fun nearest(store: KeyValueStore, today: LocalDate, withinDays: Long = 30): Pair<String, Long>? {
        val reg = read(store)
        return reg.keys().asSequence().mapNotNull { k ->
            val entry = reg.optJSONObject(k) ?: return@mapNotNull null
            val expiry = runCatching { LocalDate.parse(entry.optString("expiry")) }.getOrNull() ?: return@mapNotNull null
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, expiry)
            val kind = entry.optString("kind").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (days in 0..withinDays) kind to days else null
        }.minByOrNull { it.second }
    }

    /** After a reboot or a force-stop: schedules again what is still ahead, and forgets documents already past. */
    fun rearm(store: KeyValueStore, notifier: DailyNotifier, nowMs: Long = System.currentTimeMillis()) {
        val reg = read(store)
        for (docId in reg.keys().asSequence().toList()) {
            val entry = reg.optJSONObject(docId) ?: continue
            val ids = entry.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: continue
            val plans = plan(entry.optString("kind"), entry.optString("expiry"), nowMs, ids)
            if (plans.isEmpty()) { reg.remove(docId); continue }
            plans.forEach { runCatching { notifier.scheduleOnce(it.id, it.atMillis, it.title, it.body) } }
        }
        write(store, reg)
    }
}
