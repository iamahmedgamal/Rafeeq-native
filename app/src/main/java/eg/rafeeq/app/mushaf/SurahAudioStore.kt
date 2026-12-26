package eg.rafeeq.app.mushaf

import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Offline storage for one surah's recitation file plus its ayah timings.
 *
 * Two files per surah, side by side, so a downloaded surah plays and
 * highlights with no network at all:
 *   `<root>/<recitation>/<NNN>.mp3`  the recitation file the API pointed at
 *   `<root>/<recitation>/<NNN>.json` its ayah timings, exactly as returned
 *
 * Nothing here downloads on its own: [download] runs only when a person asks
 * for that surah, which is the rule for storing large files on the device.
 * [delete] removes both files, and the recitation folder when it empties, so
 * "مسح التحميل" really gives the space back.
 *
 * The recitation code contains a slash (`mahmoud-husary/r1`), so it becomes
 * one folder name with the slash replaced: `mahmoud-husary-r1`.
 */
class SurahAudioStore(private val root: File) {

    sealed interface State {
        /** Not on the device. */
        data object Missing : State

        /** On the device and playable without a network. */
        data class Ready(val bytes: Long, val hasTimings: Boolean) : State
    }

    sealed interface SaveResult {
        data class Saved(val bytes: Long) : SaveResult
        data class Failed(val reason: String) : SaveResult

        /** The person stopped it: nothing is left on the device. */
        data object Cancelled : SaveResult
    }

    fun directoryFor(recitationCode: String): File = File(root, folderName(recitationCode))

    fun audioFile(recitationCode: String, surah: Int): File =
        File(directoryFor(recitationCode), pad3(surah) + ".mp3")

    fun timingsFile(recitationCode: String, surah: Int): File =
        File(directoryFor(recitationCode), pad3(surah) + ".json")

    fun state(recitationCode: String, surah: Int): State {
        val audio = audioFile(recitationCode, surah)
        if (!audio.isFile || audio.length() < MIN_AUDIO_BYTES) return State.Missing
        return State.Ready(audio.length(), timingsFile(recitationCode, surah).isFile)
    }

    fun isDownloaded(recitationCode: String, surah: Int): Boolean =
        state(recitationCode, surah) is State.Ready

    /** Surahs of [recitationCode] already on the device, ascending. */
    fun downloadedSurahs(recitationCode: String): List<Int> =
        directoryFor(recitationCode).listFiles()
            ?.filter { it.isFile && it.name.endsWith(".mp3") && it.length() >= MIN_AUDIO_BYTES }
            ?.mapNotNull { it.nameWithoutExtension.toIntOrNull() }
            ?.sorted()
            .orEmpty()

    /** Everything the audio downloads currently occupy, for a storage line in settings. */
    fun storedBytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /**
     * Stores [timingsJson] (as returned by the API) and then the audio behind
     * [audioUrl]. The timings go first: a surah with sound but no timing would
     * play without a highlight, which looks broken. Both writes land through a
     * `.part` file so a killed download never leaves a half file that looks
     * ready.
     *
     * [shouldContinue] is polled while the bytes arrive: returning false is a
     * cancel, and a cancel deletes the partial file and the timings so the
     * surah stays "not downloaded" instead of half-usable.
     */
    fun download(
        recitationCode: String,
        surah: Int,
        audioUrl: String,
        timingsJson: String,
        http: MushafHttp,
        timeoutMs: Int = 60_000,
        shouldContinue: (() -> Boolean)? = null,
        onProgress: ((bytes: Long) -> Unit)? = null
    ): SaveResult {
        if (timingsJson.isBlank()) return SaveResult.Failed("مفيش توقيت للسورة دي")
        val dir = directoryFor(recitationCode)
        if (!dir.exists() && !dir.mkdirs()) return SaveResult.Failed("تعذر تجهيز مكان التحميل")
        writeAtomically(timingsFile(recitationCode, surah), timingsJson.toByteArray(Charsets.UTF_8))
            ?: return SaveResult.Failed("تعذر تخزين التوقيت")

        val target = audioFile(recitationCode, surah)
        val part = File(dir, target.name + ".part")
        var written = 0L
        var cancelled = false
        try {
            val result = http.get(audioUrl, null, null, timeoutMs)
            val stream: InputStream = result.stream
                ?: return SaveResult.Failed("تعذر تنزيل السورة")
            if (result.status !in 200..299) {
                stream.close()
                return SaveResult.Failed("تعذر تنزيل السورة")
            }
            stream.use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (shouldContinue != null && !shouldContinue()) {
                            cancelled = true
                            break
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        written += read
                        onProgress?.invoke(written)
                    }
                }
            }
            if (cancelled) {
                part.delete()
                timingsFile(recitationCode, surah).delete()
                return SaveResult.Cancelled
            }
        } catch (_: IOException) {
            part.delete()
            // The timings were written first, on purpose (the audio and its timings must never disagree), so a
            // failed audio write has to take them with it (review item, 25 Dec): the cancel and short-file paths
            // already did, and this one left a .json behind with no audio to go with it.
            timingsFile(recitationCode, surah).delete()
            return SaveResult.Failed("انقطع التحميل")
        }
        if (written < MIN_AUDIO_BYTES) {
            part.delete()
            timingsFile(recitationCode, surah).delete()
            return SaveResult.Failed("الملف اللي وصل صغير — مش تسجيل سليم")
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            part.delete()
            return SaveResult.Failed("تعذر حفظ الملف")
        }
        return SaveResult.Saved(written)
    }

    /** Removes a downloaded surah. True when nothing of it is left on the device. */
    fun delete(recitationCode: String, surah: Int): Boolean {
        audioFile(recitationCode, surah).delete()
        timingsFile(recitationCode, surah).delete()
        val dir = directoryFor(recitationCode)
        val remaining = dir.listFiles()?.filterNot { it.name.endsWith(".part") }.orEmpty()
        if (remaining.isEmpty()) dir.delete()
        return state(recitationCode, surah) is State.Missing
    }

    /** Reads the stored timings of a downloaded surah, or null when there are none. */
    fun storedTimings(recitationCode: String, surah: Int): String? {
        val file = timingsFile(recitationCode, surah)
        if (!file.isFile) return null
        return try {
            file.readText()
        } catch (_: IOException) {
            null
        }
    }

    private fun writeAtomically(target: File, bytes: ByteArray): Boolean? {
        val part = File(target.parentFile, target.name + ".part")
        return try {
            part.writeBytes(bytes)
            if (target.exists()) target.delete()
            if (part.renameTo(target)) true else {
                part.delete()
                null
            }
        } catch (_: IOException) {
            part.delete()
            null
        }
    }

    companion object {
        /** Smallest file we accept as a real recitation (an error page is a few KB). */
        const val MIN_AUDIO_BYTES: Long = 16 * 1024L

        fun folderName(recitationCode: String): String =
            recitationCode.map { c -> if (c.isLetterOrDigit() || c == '-' || c == '_') c else '-' }
                .joinToString("")

        fun pad3(surah: Int): String = surah.coerceIn(1, 114).toString().padStart(3, '0')

        /**
         * The store the app uses: `<filesDir>/mushaf/audio`, beside the
         * page cache's `mushaf` folder, so a person clearing app data
         * clears both and nothing hides outside the app's own storage.
         */
        fun underMushafRoot(filesDir: File): SurahAudioStore =
            SurahAudioStore(File(File(filesDir, "mushaf"), "audio"))
    }
}
