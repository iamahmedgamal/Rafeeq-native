package eg.rafeeq.app.services

/**
 * The one checklist (Ahmed, 19 Dec): every service in the bundled catalogue already carries its
 * papers and its steps (96 of 107 services have documents, 74 have steps). He asked for them
 * gathered on one screen with the ability to tick off what is done — no new data, only a second
 * way to read the same rows.
 *
 * The ticks are the same ticks the service detail screen already keeps: the key is
 * [docKey] with no case chosen, so a box ticked here reads ticked there. Pure logic lives here
 * so the JVM tests can hold it: the screen only draws what these functions decide.
 */
object ServiceChecklist {

    /** Services with papers to bring; a reference row with no documents is not a checklist. */
    fun withDocs(catalog: List<GovernmentService>): List<GovernmentService> =
        catalog.filter { it.documents.isNotEmpty() }

    /**
     * The storage key of one paper of one service, matching the detail screen's key for a service
     * with no case chosen (`<serviceId>||<hash of the paper>`). Kept here so the shared format is
     * visible in one place.
     */
    fun docKey(serviceId: String, doc: String): String = "$serviceId||${doc.hashCode()}"

    fun doneCount(service: GovernmentService, have: Map<String, Boolean>): Int =
        service.documents.count { have[docKey(service.id, it)] == true }

    /** Whole percent, floored: a checklist never reads 100% before the last paper is ticked. */
    fun percent(done: Int, total: Int): Int =
        if (total <= 0) 0 else (done.coerceAtLeast(0).coerceAtMost(total) * 100) / total

    /** The services whose papers are all ticked, so the screen can put finished work at the end. */
    fun finished(catalog: List<GovernmentService>, have: Map<String, Boolean>): List<GovernmentService> =
        withDocs(catalog).filter { it.documents.isNotEmpty() && doneCount(it, have) == it.documents.size }

    /** One line of progress: the papers ticked and the total, as the screen prints them. */
    fun progressLine(done: Int, total: Int): String = "$done/$total"
}
