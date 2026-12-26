package eg.rafeeq.app.profile

import java.io.File
import java.io.IOException

/** Staging lives beside the destination; no incomplete download is exposed to the installer. */
internal object UpdateArtifactFiles {
    private val SHA256 = Regex("^[0-9a-f]{64}$")

    fun target(directory: File, build: Int, sha256: String): File {
        require(build > 0 && SHA256.matches(sha256))
        // A later manifest, including one republished at the same build with a different digest,
        // cannot replace a file the system installer may still be reading.
        return File(directory, "rafeeq-update-$build-$sha256.apk")
    }

    fun pending(target: File): File {
        val parent = target.absoluteFile.parentFile ?: throw IOException("No update directory")
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw IOException("No update directory")
        }
        return File.createTempFile("rafeeq-update-", ".part", parent)
    }

    /** Only the attempt's own side file is cleaned up, on every return including coroutine cancellation. */
    suspend fun <T> withPending(target: File, action: suspend (File) -> T): T {
        val staged = pending(target)
        try {
            return action(staged)
        } finally {
            staged.delete()
        }
    }

    /** Same-directory rename or fail; copying into the destination would expose incomplete bytes. */
    fun publish(pending: File, target: File) {
        if (!pending.renameTo(target)) throw IOException("Could not publish the verified update")
    }
}
