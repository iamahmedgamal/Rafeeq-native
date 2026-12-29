package eg.rafeeq.app.services

import eg.rafeeq.app.storage.KeyValueStore

/**
 * Local-only per-service execution checklist (Item 9: «رحلة تنفيذ»):
 * stores which step indices (0..N-1) the user has checked off for a given [serviceId]
 * so they can resume where they left off without changing account sync schema.
 */
object ServiceJourneyStore {
    private const val PREFIX = "rfq_service_journey_v1_"

    fun keyFor(serviceId: String): String = PREFIX + serviceId.trim()

    fun parse(raw: String?): Set<Int> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull()?.takeIf { idx -> idx >= 0 } }.toSet()
    }

    fun encode(done: Set<Int>): String = done.filter { it >= 0 }.sorted().joinToString(",")

    fun read(store: KeyValueStore, serviceId: String): Set<Int> = parse(store.get(keyFor(serviceId)))

    fun toggle(store: KeyValueStore, serviceId: String, index: Int): Set<Int> {
        val current = read(store, serviceId)
        val next = if (index in current) current - index else current + index
        store.set(keyFor(serviceId), encode(next))
        return next
    }

    fun reset(store: KeyValueStore, serviceId: String) = store.set(keyFor(serviceId), "")

    fun progress(done: Set<Int>, total: Int): Pair<Int, Int> {
        val t = total.coerceAtLeast(0)
        val d = done.count { it in 0 until t }
        return d to t
    }
}
