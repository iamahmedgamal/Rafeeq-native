package eg.rafeeq.app.worship

import java.io.File

/**
 * Where the chosen adhan lives once it has been fetched. The cache is a plain directory so the logic can be
 * tested without Android: a fake directory and a fake fetcher are enough to prove the three states a user can be
 * in - not fetched, fetched, and fetch failed.
 */
object AdhanCache {

    fun file(dir: File, muezzin: Muezzin): File = File(dir, muezzin.cacheName)

    fun cached(dir: File, muezzin: Muezzin): Boolean = file(dir, muezzin).let { it.isFile && it.length() > 0 }

    /** A partial download must never look like a good file, so the bytes land beside it and move on success. */
    fun temp(dir: File, muezzin: Muezzin): File = File(dir, muezzin.cacheName + ".part")

    /**
     * Fetches and stores the recording. Returns the cached file, or null when the fetch failed, in which case the
     * caller keeps the source url and the user still hears the adhan if the network is there.
     */
    fun ensure(dir: File, muezzin: Muezzin, fetch: (String, File) -> Boolean): File? {
        val target = file(dir, muezzin)
        if (cached(dir, muezzin)) return target
        dir.mkdirs()
        val part = temp(dir, muezzin)
        if (!fetch(muezzin.url, part)) {
            part.delete()
            return null
        }
        if (!part.isFile || part.length() == 0L) {
            part.delete()
            return null
        }
        return if (part.renameTo(target)) target else null
    }
}
