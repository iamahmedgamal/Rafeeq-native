package eg.rafeeq.app

import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.FileExportIo
import eg.rafeeq.app.core.NoFileExportIo
import eg.rafeeq.app.export.FamilyWorkbooks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The export seam every screen depends on. Lane A's controls ask [FileExportIo.available] before they draw, so
 * these assertions are what keeps an export button from appearing on a build that cannot hand the file anywhere.
 */
class FileExportIoTest {

    private class RecordingIo(private val canShare: Boolean) : FileExportIo {
        override fun available(): Boolean = canShare
        val calls = mutableListOf<Triple<String, String, Int>>()
        override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray): Boolean {
            calls += Triple(fileName, mimeType, bytes.size)
            return canShare
        }
    }

    @Test
    fun theDefaultServicesHideEveryExportControl() {
        val services = AppServices()
        assertFalse("a build with no handoff must not offer an export", services.exportIo.available())
        assertFalse(runBlocking { services.exportIo.share("x.csv", "text/csv", byteArrayOf(1)) })
    }

    @Test
    fun aWiredSeamReceivesTheFileNameMimeTypeAndBytes() = runBlocking {
        val io = RecordingIo(canShare = true)
        val services = AppServices(exportIo = io)
        assertTrue(services.exportIo.available())
        assertTrue(services.exportIo.share("rafeeq-expenses-2026-12-05.csv", "text/csv", ByteArray(12)))
        assertTrue(io.calls.single().first.endsWith(".csv"))
        assertTrue(io.calls.single().second == "text/csv")
        assertTrue(io.calls.single().third == 12)
    }

    /** The workbooks are built in main code and handed to the same seam, with the xlsx mime type. */
    @Test
    fun bothWorkbooksArriveAtTheSeamAsXlsx() = runBlocking {
        val io = RecordingIo(canShare = true)
        val medications = FamilyWorkbooks.medications("يوسف", emptyList())
        val health = FamilyWorkbooks.health()
        assertTrue(io.share("medications.xlsx", FamilyWorkbooks.MIME_XLSX, medications))
        assertTrue(io.share("health.xlsx", FamilyWorkbooks.MIME_XLSX, health))
        assertTrue(io.calls.all { it.second == FamilyWorkbooks.MIME_XLSX })
    }
}
