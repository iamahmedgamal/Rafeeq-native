package eg.rafeeq.app.storage.seal

import java.util.concurrent.atomic.AtomicInteger

/**
 * How much of the app's local data this process could not open.
 *
 * The seal can fail for one honest reason: the Keystore key that wraps the data key is gone (a device that
 * lost its Keystore, a restore of the preferences without the key). When that happens every sealed value
 * reads as unreadable, and the app would otherwise look simply empty - «مفيش مصاريف», «مفيش محادثات» - with
 * nothing telling the person that their data still exists on the device and cannot be read.
 *
 * So the count is kept here, one place, and the account screen shows one line when it is above zero. It is
 * a system state, not a design element: no colour choice, no layout, just the truth.
 *
 * Nothing here is persisted: the counter describes this process, and it starts at zero on the next launch,
 * where the same unreadable values are found again by the first read.
 */
object SealHealth {

    private val count = AtomicInteger(0)

    @Volatile private var lastKey: String = ""

    /** Records one value that was sealed and did not open. [key] is for a diagnostic, never shown. */
    fun note(key: String = "") {
        count.incrementAndGet()
        if (key.isNotEmpty()) lastKey = key
    }

    /** Values this process found sealed and could not open. */
    val unreadable: Int get() = count.get()

    /** Whether the account screen should say that some local data cannot be opened. */
    fun needsAttention(): Boolean = count.get() > 0

    /** The key of the last unreadable value, for a report. Not a value, and not shown to anyone. */
    fun lastKey(): String = lastKey

    /** Tests only: forget what this process has seen. */
    fun reset() {
        count.set(0)
        lastKey = ""
    }
}
