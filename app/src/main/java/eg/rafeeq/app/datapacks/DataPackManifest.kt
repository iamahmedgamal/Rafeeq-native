package eg.rafeeq.app.datapacks

import java.security.MessageDigest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Versioned data packs (Ahmed data direction, 2026-12-11): base data ships
 * inside the APK and no screen open ever reads Firebase. The only server
 * read is one small version manifest; a changed pack version downloads its
 * diff, an unchanged one keeps the bundled/installed copy. The dashboard
 * controls diffs and versions, never individual reads.
 *
 * This file is pure (no Android types) so the decision logic is unit-tested
 * on the JVM: given the manifest and what is installed, decide exactly which
 * packs to download, and verify a downloaded pack before it may replace
 * anything. The bundled copy is always the floor: any doubt, keep it.
 */
data class PackEntry(
    val id: String,
    val version: Int,
    val sha256: String,
    val sizeBytes: Long,
    val url: String,
    val minAppVersion: Int = 0,
)

data class DataManifest(
    val manifestVersion: Int,
    val generatedAt: String,
    val packs: List<PackEntry>,
)

/** Serializes the stamp check, fetch, install and final retry stamp as one suspendable operation. */
internal class DataPackCheckGate {
    private val mutex = Mutex()
    suspend fun <T> run(block: suspend () -> T): T = mutex.withLock { block() }
}

object DataPackLogic {

    /** Manifest check cadence: at most once per [CHECK_INTERVAL_MS], on app start/resume only. */
    const val CHECK_INTERVAL_MS: Long = 6L * 60 * 60 * 1000

    fun shouldCheck(lastCheckMs: Long, nowMs: Long): Boolean =
        // nowMs < lastCheckMs is a clock that was set forward and then corrected (review, 7.4): the subtraction is
        // negative, so the old comparison said "not yet" for as long as the wrong date was ahead - on cheap phones
        // that is years, and prayer, transport and service data froze silently. A stamp from the future is not a
        // reason to skip a check.
        lastCheckMs <= 0L || nowMs < lastCheckMs || nowMs - lastCheckMs >= CHECK_INTERVAL_MS

    /**
     * Packs worth downloading: known id, strictly newer than installed
     * (bundled counts as its registry version), app new enough, sane
     * size/hash/url. Unknown ids are ignored, never installed blind.
     */
    fun updatesFor(
        manifest: DataManifest,
        installedVersions: Map<String, Int>,
        knownIds: Set<String>,
        appVersionCode: Int,
    ): List<PackEntry> = manifest.packs.filter { entry ->
        entry.id in knownIds &&
            entry.version > (installedVersions[entry.id] ?: 0) &&
            appVersionCode >= entry.minAppVersion &&
            entry.sizeBytes > 0 &&
            entry.sha256.length == 64 &&
            entry.url.startsWith("https://")
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** A download may install only if size and hash match the manifest exactly. */
    fun verify(entry: PackEntry, bytes: ByteArray): Boolean =
        bytes.size.toLong() == entry.sizeBytes &&
            sha256Hex(bytes).equals(entry.sha256, ignoreCase = true)
}
