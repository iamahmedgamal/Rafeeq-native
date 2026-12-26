package eg.rafeeq.app.mushaf

import java.io.File

/** One writer for the shared coordinate DB; all entry points call this off the main thread. */
internal object MushafAyahinfoDownloadGate {
    @Synchronized
    fun ensure(
        target: File,
        isValid: (File) -> Boolean = { MushafAyahinfo.SqliteAyahinfoStore(it).isAvailable() },
        download: () -> MushafArchive.DbFetch?,
    ): MushafArchive.DbFetch? {
        return try {
            // A nonempty DB can still have a corrupt or incorrect schema.
            if (isValid(target)) return null
            val result = download()
            if (result is MushafArchive.DbFetch.Downloaded && !isValid(target)) {
                MushafArchive.DbFetch.Failed(MushafArchive.ArchiveError.IoError("ayahinfo schema invalid"))
            } else {
                result
            }
        } catch (e: Exception) {
            MushafArchive.DbFetch.Failed(
                MushafArchive.ArchiveError.IoError("ayahinfo: ${e.javaClass.simpleName}"),
            )
        }
    }
}
