package eg.rafeeq.app.storage.seal

import java.io.File

/**
 * The pure half of [SealMigration]: the rules for turning plain data into sealed data, with no Android in
 * sight so they can be covered by ordinary unit tests.
 *
 * Both functions are idempotent and both refuse to invent data: a blank value has nothing to hide, a value
 * already sealed is left byte-for-byte alone, and a file that cannot be sealed keeps its original bytes
 * rather than being replaced with something that opens.
 */
object SealSweep {

    /**
     * Seals every plain value in [values] in place and answers how many it rewrote. Blank values are
     * skipped (the stores already read them as nothing), and sealed values are skipped by one string
     * comparison, so a second run costs almost nothing.
     */
    fun sweep(values: MutableMap<String, String>, seal: LocalSeal): Int {
        var rewritten = 0
        for ((key, raw) in values.entries.toList()) {
            if (raw.isBlank() || seal.isSealedText(raw)) continue
            values[key] = seal.sealText(raw)
            rewritten++
        }
        return rewritten
    }

    /**
     * Seals one file if it is not sealed already. Answers true when it rewrote the file.
     *
     * Written to a temp file and renamed, like every other file the app rewrites: a phone that loses power
     * mid-write must keep the last complete file, not a half-sealed one.
     */
    fun sealFile(file: File, seal: LocalSeal): Boolean {
        if (!file.isFile) return false
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return false
        if (bytes.isEmpty() || seal.isSealedBytes(bytes)) return false
        val tmp = File(file.path + ".sealed.tmp")
        return try {
            tmp.writeBytes(seal.sealBytes(bytes))
            if (!tmp.renameTo(file)) throw java.io.IOException("rename failed")
            true
        } catch (e: Exception) {
            tmp.delete()
            false
        }
    }
}
