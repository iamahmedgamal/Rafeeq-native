package eg.rafeeq.app.datapacks

import android.content.Context
import eg.rafeeq.app.core.AndroidHttp
import eg.rafeeq.app.core.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Manifest check + diff download. Runs on app start/resume at most once per
 * [DataPackLogic.CHECK_INTERVAL_MS]; never on screen open, never blocking
 * launch, never touching Firebase. The manifest and pack files are static
 * files on the existing Pages deployment (CDN-cached, no function
 * invocation, no Firestore reads), so a dashboard publish reaches users in
 * minutes at zero read cost.
 */
object DataPackUpdater {

    const val MANIFEST_PATH = "/data/manifest.json"
    private const val PREFS = "datapacks"
    private const val KEY_LAST_CHECK = "last_check_ms"

    /** Fire-and-forget from MainActivity; safe to call on every start/resume. */
    fun checkAsync(context: Context, appVersionCode: Int) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { check(appContext, AndroidHttp(), appVersionCode) }
        }
    }

    suspend fun check(context: Context, http: Http, appVersionCode: Int): Int {
        val prefs = eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS)
        val now = System.currentTimeMillis()
        if (!DataPackLogic.shouldCheck(prefs.getLong(KEY_LAST_CHECK, 0L), now)) return 0
        // The live pack API first (Muse, 16 Dec): the dashboard publishes there, and the
        // static /data/manifest.json is a 404 on the deployment — reading only it meant
        // no dashboard pack ever reached a native device.
        val apiManifest = http.getJson("/api/account?action=pack_manifest")
        val apiPacks = apiManifest?.optJSONObject("packs")
        if (apiPacks != null) {
            var installedApi = 0
            var failedApi = 0
            // Document packs only: the live manifest also carries data packs
            // (services, transitData…) whose hash versions must never overwrite
            // the int-version pointer the bundled-data loaders read.
            for (pack in DataPacks.REGISTRY.filter { it.id in DataPacks.DOCUMENT_PACK_IDS }) {
                val hash = apiPacks.optString(pack.id, "").trim()
                if (hash.isEmpty() || hash == DataPacks.installedHash(context, pack.id)) continue
                // Shape-check before the hash is interpolated into the request
                // URL or used as a filename; a malformed manifest value is a
                // failed pack (retried next start), never a fetched path.
                if (!DataPacks.isDocumentHash(hash)) { failedApi++; continue }
                val body = http.getJson("/api/account?action=pack&name=${pack.id}&v=$hash")
                if (body == null) { failedApi++; continue }
                if (DataPacks.installDocument(context, pack.id, hash, body.toString())) installedApi++
                else failedApi++
            }
            // Data packs (bus lines, train fares, services, products) in their own hash pointer: the int pointer
            // the bundled loaders read is never touched, so a publish here cannot drop an installed int diff.
            // A publish in the wrong shape is refused by installHashData, not mapped by guesswork — and a
            // refusal counts as a failure, so the check is not stamped and the next start tries again.
            for (pack in DataPacks.REGISTRY.filter { it.id in DataPacks.HASH_DATA_PACK_IDS }) {
                val hash = apiPacks.optString(pack.id, "").trim()
                if (hash.isEmpty() || !DataPacks.isDocumentHash(hash)) continue
                if (hash == DataPacks.installedDataHash(context, pack.id)) continue
                val body = http.getJson("/api/account?action=pack&name=${pack.id}&v=$hash")
                if (body == null) { failedApi++; continue }
                // A refused or failed hash install counts as a failure too: stamping the check as done would make
                // the next attempt wait out the whole interval on a pack that never landed.
                if (DataPacks.installHashData(context, pack.id, hash, body.toString())) installedApi++ else failedApi++
            }
            // Stamp only when nothing failed: a failed pack retries next start
            // instead of waiting out the whole check interval.
            if (failedApi == 0) prefs.putLong(KEY_LAST_CHECK, now)
            if (installedApi > 0) {
                try { eg.rafeeq.app.widget.PrayerCardBackground.sync(context) } catch (_: Exception) { }
            }
            return installedApi
        }
        val manifestJson = http.getJson(MANIFEST_PATH) ?: return 0
        val manifest = parseManifest(manifestJson) ?: return 0
        // Stamp only after a manifest actually arrived: a failed check retries next start.
        prefs.putLong(KEY_LAST_CHECK, now)
        val updates = DataPackLogic.updatesFor(
            manifest = manifest,
            installedVersions = DataPacks.installedVersions(context),
            knownIds = DataPacks.REGISTRY.map { it.id }.toSet(),
            appVersionCode = appVersionCode,
        )
        var installed = 0
        for (entry in updates) {
            val bytes = runCatching { http.getBytes(entry.url) }.getOrNull() ?: continue
            if (DataPacks.install(context, entry, bytes)) installed++
        }
        return installed
    }

    fun parseManifest(json: JSONObject): DataManifest? = runCatching {
        val packsJson = json.optJSONArray("packs") ?: return null
        val packs = buildList {
            for (i in 0 until packsJson.length()) {
                val item = packsJson.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                add(
                    PackEntry(
                        id = id,
                        version = item.optInt("version", 0),
                        sha256 = item.optString("sha256"),
                        sizeBytes = item.optLong("size", 0L),
                        url = item.optString("url"),
                        minAppVersion = item.optInt("minAppVersion", 0),
                    )
                )
            }
        }
        DataManifest(
            manifestVersion = json.optInt("manifestVersion", 1),
            generatedAt = json.optString("generatedAt"),
            packs = packs,
        )
    }.getOrNull()
}
