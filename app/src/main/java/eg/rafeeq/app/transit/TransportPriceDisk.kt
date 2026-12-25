package eg.rafeeq.app.transit

import java.io.File
import java.io.FileOutputStream

/**
 * The transport-price snapshot this device installed from the network, on disk.
 *
 * One directory per snapshot, named by its index's digest ([TransportPriceBatch.key]); a `current` file that names
 * the live one; a `previous` one kept for rollback. Installs are atomic in the same way the data packs are: write
 * to a temp file in the same directory, sync, rename over the target, and flip the pointer last — so a crash or a
 * failed write leaves the last good snapshot live, never a half-written one.
 *
 * Pure `java.io`: no Android types, so the pointer/rollback rules run in a JVM test against a temp directory.
 * The production store shares one disk instance: serialize its operations, not its network reads. A stale-key
 * check alone is not atomic with the following pointer rewrite; overlapping refresh/rollback/prune can otherwise
 * overwrite the same temporary file or delete the new live batch. Reentrant synchronized methods deliberately
 * keep the whole disk transaction under one monitor.
 */
class TransportPriceDisk(private val root: File) {

    private val pointer = File(root, "current")
    private val previousPointer = File(root, "previous")
    private val rejectedFile = File(root, "rejected")

    /** How many refused snapshot keys are remembered. A bad publish is one key; eight is a year of mistakes. */
    private val rejectedCap = 8

    @Synchronized
    fun currentKey(): String? = readKey(pointer)

    @Synchronized
    fun previousKey(): String? = readKey(previousPointer)

    private fun readKey(file: File): String? =
        runCatching { file.readText(Charsets.UTF_8).trim() }.getOrNull()?.takeIf { TransportPriceBatch.isKey(it) }

    /** The installed index text, verified against the key it was stored under. Null when absent or tampered with. */
    @Synchronized
    fun indexText(key: String): String? {
        if (!TransportPriceBatch.isKey(key)) return null
        val text = runCatching { File(dir(key), "index.json").readText(Charsets.UTF_8) }.getOrNull() ?: return null
        return text.takeIf { TransportPriceBatch.key(it) == key }
    }

    /** One chunk of snapshot [key]; null when it was never downloaded or its name is not a plain file name. */
    @Synchronized
    fun chunk(key: String, mode: String, file: String): ByteArray? {
        if (!TransportPriceBatch.isKey(key)) return null
        if (mode != "bus" && mode != "train") return null
        if (!TransportPriceBatch.isFileName(file)) return null
        return runCatching { File(File(dir(key), mode), file).readBytes() }.getOrNull()
    }

    @Synchronized
    fun putChunk(key: String, mode: String, file: String, bytes: ByteArray): Boolean {
        if (!TransportPriceBatch.isKey(key)) return false
        if (mode != "bus" && mode != "train") return false
        if (!TransportPriceBatch.isFileName(file)) return false
        if (currentKey() != key) return false // a rolled-back snapshot must not collect new files
        val folder = File(dir(key), mode).apply { mkdirs() }
        val temp = File(folder, "$file.tmp")
        val target = File(folder, file)
        return runCatching {
            writeSynced(temp, bytes)
            check(renameOver(temp, target)) { "rename failed" }
            true
        }.getOrElse {
            runCatching { temp.delete() }
            false
        }
    }

    /**
     * Make [key] the live snapshot. The index file is written and synced first, the pointer flips last, and the
     * snapshot it replaced becomes the rollback target. A refused key (one this device already found broken) is
     * never installed again, so a bad publish cannot come back on the next refresh.
     */
    @Synchronized
    fun install(key: String, text: String): Boolean {
        if (!TransportPriceBatch.isKey(key) || TransportPriceBatch.key(text) != key) return false
        if (isRejected(key)) return false
        val live = currentKey()
        if (live == key) return false
        val directory = dir(key).apply { mkdirs() }
        val temp = File(directory, "index.json.tmp")
        val pointerTemp = File(root, "current.tmp")
        val previousTemp = File(root, "previous.tmp")
        return runCatching {
            writeSynced(temp, text.toByteArray(Charsets.UTF_8))
            check(renameOver(temp, File(directory, "index.json"))) { "index rename failed" }
            if (live != null) {
                writeSynced(previousTemp, live.toByteArray(Charsets.UTF_8))
                check(renameOver(previousTemp, previousPointer)) { "previous rename failed" }
            }
            writeSynced(pointerTemp, key.toByteArray(Charsets.UTF_8))
            check(renameOver(pointerTemp, pointer)) { "pointer rename failed" }
            prune()
            true
        }.getOrElse {
            runCatching { temp.delete() }
            runCatching { pointerTemp.delete() }
            runCatching { previousTemp.delete() }
            false
        }
    }

    /**
     * Drop [key] and go back to the snapshot it replaced. Returns the key that is live afterwards, or null when
     * the device has nothing installed and the bundled copy answers. The refused key is remembered so the same
     * batch is not adopted again on the next refresh.
     */
    @Synchronized
    fun rollback(key: String, reject: Boolean = true): String? {
        if (reject) reject(key)
        // Only the batch that is live may be rolled back (build review, 25 Dec): two overlapping refreshes used to
        // let the older one move the pointer out from under the newer one, so the device landed on a snapshot
        // neither of them had decided on. A key that is no longer current is simply remembered as refused.
        if (currentKey() != key) return currentKey()
        val previous = previousKey()?.takeIf { it != key && File(dir(it), "index.json").isFile }
        val pointerTemp = File(root, "current.tmp")
        val moved = runCatching {
            if (previous == null) {
                check(!pointer.exists() || pointer.delete()) { "pointer removal failed" }
            } else {
                writeSynced(pointerTemp, previous.toByteArray(Charsets.UTF_8))
                check(renameOver(pointerTemp, pointer)) { "pointer rename failed" }
            }
        }.isSuccess
        // A failed rollback must not delete the still-live index or its only rollback target.
        // Never fall back to truncating the live pointer with a non-atomic write.
        if (!moved) return currentKey()
        runCatching { previousPointer.delete() }
        runCatching { dir(key).deleteRecursively() }
        return currentKey()
    }

    @Synchronized
    fun isRejected(key: String): Boolean = rejectedKeys().contains(key)

    @Synchronized
    fun reject(key: String) {
        if (!TransportPriceBatch.isKey(key)) return
        val keys = (rejectedKeys() + key).distinct().takeLast(rejectedCap)
        runCatching {
            root.mkdirs()
            rejectedFile.writeText(keys.joinToString("\n"), Charsets.UTF_8)
        }
    }

    @Synchronized
    fun rejectedKeys(): List<String> =
        runCatching { rejectedFile.readText(Charsets.UTF_8).split('\n') }.getOrNull()
            ?.map { it.trim() }?.filter { TransportPriceBatch.isKey(it) } ?: emptyList()

    /** Keep the live snapshot and its rollback target; anything else (and any stale temp) goes. */
    @Synchronized
    fun prune() {
        val keep = setOfNotNull(currentKey(), previousKey())
        root.listFiles()?.forEach { file ->
            if (file.isDirectory && file.name !in keep) file.deleteRecursively()
            if (file.isFile && file.name.endsWith(".tmp")) file.delete()
        }
    }

    private fun dir(key: String): File = File(root, key)

    private fun renameOver(temp: File, target: File): Boolean =
        temp.absoluteFile.parentFile == target.absoluteFile.parentFile && temp.renameTo(target)

    private fun writeSynced(file: File, bytes: ByteArray) {
        FileOutputStream(file).use { out ->
            out.write(bytes)
            out.flush()
            out.fd.sync()
        }
    }
}
