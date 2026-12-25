package eg.rafeeq.app.worship.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.worship.MushafIndex
import eg.rafeeq.app.worship.MushafPage
import eg.rafeeq.app.worship.MushafMetaPack
import eg.rafeeq.app.worship.MushafPageFetch
import eg.rafeeq.app.worship.TafsirFetch
import eg.rafeeq.app.worship.TafsirItem
import eg.rafeeq.app.worship.WorshipStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * The mushaf on the device: page rasters as files under `files/mushaf`, page text and tafsir in the store
 * under the legacy keys, so an imported store serves its pages offline exactly as before.
 *
 * A page that is not on the device and cannot be fetched stays absent. Nothing here invents a page: the
 * reader draws what is on disk and says the rest is not downloaded.
 */
class MushafOffline(context: Context, private val services: AppServices) : MushafCache, MushafTafsir {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, DIR)
    private val store: WorshipStore = KvWorship(services.store)

    /** The page raster: decoded from the downloaded file, null when the page is not on the device. */
    val images: MushafPageSource = object : MushafPageSource {
        override fun page(page: Int): ImageBitmap? = decode(page)
    }

    /** The page's ayahs from the store; null when this page's text was never fetched. */
    val texts: MushafPageText = object : MushafPageText {
        override fun page(page: Int): MushafPage? =
            MushafPageFetch.readCache(store, page) ?: MushafMetaPack.page(appContext, page)
    }

    fun file(page: Int) = File(dir, fileName(page))

    override fun cachedPages(): Int = dir.listFiles()?.count { it.isFile && it.name.endsWith(".png") && it.length() > 0 } ?: 0

    override fun isCached(page: Int): Boolean = file(page).let { it.isFile && it.length() > 0 }

    /** One page raster, written only once the whole image arrived; a failed fetch leaves the folder as it was. */
    override suspend fun download(page: Int): Boolean = withContext(Dispatchers.IO) {
        if (isCached(page)) return@withContext true
        val bytes = fetch(MushafIndex.mushafPngUrl(page)) ?: return@withContext false
        if (bytes.isEmpty()) return@withContext false
        // The temp file is named outside the try so the failure path can remove it (build review, 25 Dec): a
        // write that threw - full disk, a bad stream - left the ".part" file behind for good, and the folder kept
        // growing with pages that never arrived.
        val part = File(dir, fileName(page) + ".part")
        try {
            dir.mkdirs()
            part.writeBytes(bytes)
            if (!part.renameTo(file(page))) {
                part.delete()
                return@withContext false
            }
        } catch (e: Exception) {
            part.delete()
            return@withContext false
        }
        isCached(page)
    }

    override fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    override fun items(page: Int, edition: String): List<TafsirItem> = TafsirFetch.readCache(store, edition, page)

    /**
     * The page as the reader needs it: the raster if it is missing, then the text. Both are cache-first, so a
     * page already on the device costs nothing; offline both stay absent and the reader says so.
     */
    suspend fun ensurePage(page: Int) {
        if (!isCached(page)) download(page)
        // A page the bundled pack carries needs no request at all; the store cache keeps whatever a newer fetch
        // wrote, and only a page neither of them has goes to the network.
        if (MushafPageFetch.readCache(store, page) == null && MushafMetaPack.page(appContext, page) != null) return
        MushafPageFetch.ensure(store, page) { url -> json(url) }
    }

    /** The tafsir of one page in one edition, fetched only when it is not already cached for that edition. */
    suspend fun ensureTafsir(page: Int, edition: String) {
        if (TafsirFetch.readCache(store, edition, page).isNotEmpty()) return
        TafsirFetch.load(store, page, edition, MushafPageFetch.readCache(store, page)) { url -> json(url) }
    }

    private suspend fun json(url: String): JSONObject? = try { services.http.getJson(url) } catch (e: Exception) { null }

    private suspend fun fetch(url: String): ByteArray? = try { services.http.getBytes(url) } catch (e: Exception) { null }

    private fun decode(page: Int): ImageBitmap? = try {
        val f = file(page)
        if (f.isFile && f.length() > 0) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
    } catch (e: Exception) {
        null
    }

    companion object {
        const val DIR = "mushaf"

        /** The page file name, the same three-digit numbering the CDN uses for the same page. */
        fun fileName(page: Int): String = "page_" + page.toString().padStart(3, '0') + ".png"
    }
}
