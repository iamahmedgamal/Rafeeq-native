package eg.rafeeq.app.core

/**
 * Hands a generated file to Android: one sharing path for every export (expenses CSV and PDF, vault documents).
 * The real implementation writes the bytes to the app cache and shares them through the FileProvider already
 * declared for [eg.rafeeq.app.vault.AndroidVaultPdfIo]; there is one provider and one chooser, not two.
 */
interface FileExportIo {
    fun available(): Boolean

    /** Share [bytes] as [fileName] with [mimeType]. Returns false when the share could not be started. */
    suspend fun share(fileName: String, mimeType: String, bytes: ByteArray): Boolean
}

/** Nothing to share with yet: [available] is false so every export control hides itself. */
object NoFileExportIo : FileExportIo {
    override fun available(): Boolean = false
    override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray): Boolean = false
}
