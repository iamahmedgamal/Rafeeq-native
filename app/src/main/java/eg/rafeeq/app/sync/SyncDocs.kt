package eg.rafeeq.app.sync

/**
 * The sync document set: one Firestore document per data group, under
 * `users/{uid}/sync/{docId}` (see SYNC.md).
 *
 * Every document carries the same envelope — [SyncEnvelope] — so a reader never has to
 * guess which write is newer: `updatedAt` (client epoch millis) decides, per document,
 * and the rule is last-write-wins (documented in SYNC.md, including the first-sync
 * exception where the device in hand wins).
 *
 * Nothing here is a secret: the vault document holds ciphertext only (see VaultSync).
 * The PIN, the derived key and the legacy PIN hash never leave the device.
 */
object SyncDocs {
    /** Bump when a payload shape changes incompatibly. Readers refuse other versions. */
    const val SCHEMA_VERSION = 1

    const val VAULT = "vault"
    const val EXPENSES = "expenses"
    const val GOALS = "goals"
    const val SETTINGS = "settings"
    const val HOME_ORDER = "homeOrder"

    /** The prayer log and the khatma progress. Scheduled alarms are NOT here: they belong to the device. */
    const val WORSHIP = "worship"

    /** The trips a person saved in transit (rfq_metro_saved). */
    const val TRIPS = "trips"

    /** The assistant's saved conversations, newest fifteen. */
    const val CHATS = "chats"


    /** FCM token only — written by [FcmTokenSync], read by whoever sends pushes later. */
    const val META = "meta"

    /**
     * The user-data documents, in sync order. META is not user data and syncs separately.
     *
     * VAULT is not here and no longer travels through Firestore: the encrypted backup lives in the person's own
     * Drive (see VaultDriveBackup), where it is visible, large enough for a vault with photos, and deleted with
     * the account if they ask. The constant stays only because the id is still in the published rules.
     */
    val ALL = listOf(EXPENSES, GOALS, SETTINGS, HOME_ORDER, WORSHIP, TRIPS, CHATS)

    /** Firestore allows 1 MiB per document. Stay safely under it; anything bigger is
     * skipped with a recorded reason instead of failing the write (see [SyncEngine]).
     * Firestore counts UTF-8 bytes, not Kotlin UTF-16 code units. Leave room for the envelope. */
    const val MAX_PAYLOAD_BYTES = 900_000
    @Deprecated("Use payloadTooLarge; Firestore limits UTF-8 bytes")
    const val MAX_PAYLOAD_CHARS = MAX_PAYLOAD_BYTES
    fun payloadTooLarge(payload: String): Boolean = payload.toByteArray(Charsets.UTF_8).size > MAX_PAYLOAD_BYTES

    const val COLLECTION = "sync"
}

/**
 * One synced document. `payload` is a JSON string (not a nested map) so the local
 * stores can round-trip their raw values verbatim — a shape the reader does not
 * understand yet still syncs without loss.
 */
data class SyncEnvelope(
    val schemaVersion: Int = SyncDocs.SCHEMA_VERSION,
    val updatedAt: Long,
    val payload: String
)
