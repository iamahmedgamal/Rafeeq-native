package eg.rafeeq.app.services

import eg.rafeeq.app.i18n.NotificationsChrome

import eg.rafeeq.app.core.AppServices
import org.json.JSONObject

/**
 * Service reminders («ذكّرني» on a service): one reminder, on a date the person picked, editable and cancellable.
 *
 * The notification id used to be derived inline as
 * `20000 + (service.id.hashCode() and 0x3FFF)` — a 14-bit truncation, so two
 * different services could land on the same id and silently replace each
 * other's alarm (and there was no cancel path at all: once armed, a daily
 * reminder could never be turned off from the UI).
 *
 * Now ids are allocated, not derived: a persisted registry maps service id
 * to a notification id inside the same 20000..36383 band. Allocation starts
 * at the old hash slot (so an already-armed reminder keeps its id where
 * possible) and probes forward for the first free slot, so two armed
 * services can never share an id. The registry entry is also the armed
 * state the UI reads, and cancelling removes it and cancels the alarm —
 * including the legacy derived id, so a reminder armed by an older build
 * is cleaned up too.
 */
object ServiceReminders {
    const val BASE = 20000
    const val SPAN = 0x4000
    private const val KEY = "rfq_service_reminders"

    /** The old derived slot; kept as the allocation starting point. */
    fun legacyId(serviceId: String): Int = BASE + (serviceId.hashCode() and 0x3FFF)

    private fun registry(services: AppServices): JSONObject =
        runCatching { JSONObject(services.store.get(KEY) ?: "{}") }.getOrDefault(JSONObject())

    private fun save(services: AppServices, reg: JSONObject) {
        services.store.set(KEY, reg.toString())
    }

    fun isArmed(services: AppServices, serviceId: String): Boolean =
        registry(services).has(serviceId)

    /**
     * When the armed reminder fires, or null when the service is not armed. A reminder armed by an older build is a
     * daily one with no date recorded: it answers 0 so the UI can still cancel it and set a dated one instead.
     */
    fun armedAt(services: AppServices, serviceId: String): Long? {
        val raw = registry(services).opt(serviceId) ?: return null
        if (raw is JSONObject) return raw.optLong("at", 0L)
        return 0L
    }

    /** The allocated notification id of an entry, whichever shape the registry holds. */
    private fun idOf(reg: JSONObject, serviceId: String): Int {
        val raw = reg.opt(serviceId) ?: return -1
        return if (raw is JSONObject) raw.optInt("id", -1) else (raw as? Int ?: -1)
    }

    fun armedIds(services: AppServices): Set<String> {
        val reg = registry(services)
        return reg.keys().asSequence().toSet()
    }

    /**
     * Allocates (or returns the existing) collision-free id for [serviceId]
     * and records it. Pure allocation over the persisted registry: the same
     * service always gets the same id while armed, and no two armed
     * services share one.
     */
    fun allocate(services: AppServices, serviceId: String): Int {
        val reg = registry(services)
        val existing = idOf(reg, serviceId)
        if (existing in BASE until BASE + SPAN) return existing
        val taken = reg.keys().asSequence().map { idOf(reg, it) }.toSet()
        var slot = legacyId(serviceId)
        while (slot in taken) {
            slot = BASE + (slot - BASE + 1) % SPAN
        }
        reg.put(serviceId, JSONObject().put("id", slot))
        save(services, reg)
        return slot
    }

    /**
     * Arms ONE reminder at [atMillis] - a date the person chose, not a daily 09:00 the app decided (Ahmed, 22 Dec,
     * from his video: «تذكير واحد بتاريخ اختاره هو + تعديل + إلغاء»). Arming again on the same service replaces the
     * instant and keeps the id, so editing a reminder is one call and cannot leave two alarms behind.
     */
    fun arm(services: AppServices, service: GovernmentService, atMillis: Long): Boolean {
        // Was a reminder already armed for this service? An edit reuses the id, so a rejected new time must not
        // drop the registry entry while the old alarm is still in AlarmManager (Gemini review, 23 Dec): that
        // left an alarm nobody could cancel.
        val hadExisting = idOf(registry(services), service.id) in BASE until BASE + SPAN
        val id = allocate(services, service.id)
        val ok = services.notifier.scheduleOnce(
            id, atMillis,
            NotificationsChrome.tr("تذكير بخدمة حكومية"),
            NotificationsChrome.tr(
                "{name} — راجع الأوراق والخطوات المطلوبة.",
                mapOf("name" to service.name),
            ),
        )
        val reg = registry(services)
        if (!ok) {
            // Nothing new was armed. Only forget the entry when there was nothing armed before - otherwise the
            // previous alarm is still live and removing the entry makes it impossible to cancel.
            if (!hadExisting) reg.remove(service.id)
        } else {
            reg.put(service.id, JSONObject().put("id", id).put("at", atMillis))
        }
        save(services, reg)
        return ok
    }

    /** Cancels the reminder and forgets its allocation. */
    fun cancel(services: AppServices, serviceId: String) {
        val reg = registry(services)
        val id = idOf(reg, serviceId)
        if (id in BASE until BASE + SPAN) services.notifier.cancel(id)
        // A reminder armed by an older build sits on the derived id, which
        // may differ from the allocated one; cancel that too. If another
        // armed service now owns that slot, its registry entry protects it.
        val legacy = legacyId(serviceId)
        val legacyOwnedByOther = reg.keys().asSequence()
            .any { it != serviceId && idOf(reg, it) == legacy }
        if (legacy != id && !legacyOwnedByOther) services.notifier.cancel(legacy)
        reg.remove(serviceId)
        save(services, reg)
    }
}
