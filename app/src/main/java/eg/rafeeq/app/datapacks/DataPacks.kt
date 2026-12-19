package eg.rafeeq.app.datapacks

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Registry of bundled datasets that may receive dashboard diffs, plus the
 * on-device store for installed pack versions.
 *
 * Floor rule: [readText] returns the installed diff only when it exists and
 * parses; every other path returns the bundled asset. A corrupt or partial
 * install can therefore never take a screen down or show half data.
 * Installs are atomic: write to a temp file in the same directory, verify,
 * then rename over the version file and flip the pointer last.
 */
object DataPacks {

    data class Pack(
        val id: String,
        val bundledAsset: String?,
        val bundledRawRes: Int = 0,
        /** Version of the copy inside this APK; a diff must be newer to replace it. */
        val bundledVersion: Int = 1,
    )

    /** Every dataset the dashboard may version. Mushaf pages are NOT a pack: they ship in the APK. */
    val REGISTRY: List<Pack> = listOf(
        Pack("services", "data/services.json"),
        Pack("offices", "data/offices.json"),
        Pack("schools", "data/schools.json"),
        // Remote-control contract (config/RemoteConfig.kt): no bundled asset —
        // bundled defaults in code are current behaviour; a dashboard publish
        // arrives as this pack's diff and replaces them whole.
        Pack("remote-config", null),
        // Dashboard prayer-card background (preset/upload + dated rows): no bundled asset —
        // bundled Azhar is the floor; a dashboard publish arrives as this pack diff.
        Pack("prayerCard", null),
        // Dashboard daily cards (cardTemplates: templates cap 200 + daily pin):
        // no bundled asset — the bundled deck is the floor.
        Pack("cardTemplates", null),
        // Dashboard studio assets (avatars, frames, backgrounds) and the custom avatar list: the two settings
        // documents the web reads, delivered as packs. No bundled copy — an empty catalog draws what the app
        // always drew, and the sheet's studio sections stay hidden until a publish arrives.
        Pack("profileAssets", null),
        Pack("customAvatars", null),
        // Dashboard-editable rows (Ahmed rule): bus lines/fares, train fares
        // and products update as pack diffs, never a new build. Bundled
        // assets are the floor; loaders read through readText (PackLoaders).
        Pack("bus-data", "data/bus-data.json"),
        Pack("train-fares", "data/train-fares.json"),
        Pack("products", "data/products.json"),
        // transit_data / transit_extra are res/raw today; they join once their
        // loaders read through here (raw ids are build-specific, asset paths are not).
    )

    fun pack(id: String): Pack? = REGISTRY.firstOrNull { it.id == id }

    /**
     * The only packs the live document API may install. Everything else in
     * [REGISTRY] keeps an int-version pointer over a bundled asset; a hash
     * pointer there would silently drop the installed diff back to bundled.
     * The restriction lives here, not only in the updater's loop, so no
     * future caller can cross the two pointer schemes.
     */
    val DOCUMENT_PACK_IDS: Set<String> = setOf("prayerCard", "cardTemplates", "profileAssets", "customAvatars")

    /**
     * Data packs the live API may install by hash, in their own pointer file so the int pointer the bundled
     * loaders read is never written over (the reason they were excluded before). The reader tries the hash
     * install first, then the int diff, then the bundled asset — a corrupt or half-published pack falls back
     * instead of blanking a screen.
     *
     * The publisher must send these in the bundled shape (the keys of the bundled data files), not the flat rows[] shape
     * the transitData pack carries; [DATA_PACK_SHAPE] is the gate that refuses anything else.
     */
    val HASH_DATA_PACK_IDS: Set<String> = setOf("services", "offices", "schools", "bus-data", "train-fares", "products")

    /**
     * The array that carries each data pack's rows, and therefore the shape a publish must arrive in. A publish
     * is refused when that key is missing, when it is not an array, or when it holds fewer rows than the copy in
     * the APK: the cloud copy today is a handful of corrections, and letting it win would empty the screen rather
     * than freeze it.
     *
     * This is a decision, not an oversight: the hash lane replaces a pack whole. A correction-only publish — a
     * handful of fixed rows over a full bundled file — is refused by design, because the app has no per-id merge
     * for these six and a thin document would blank the screen. Merging by id is a separate change (a delta lane),
     * and until it exists a correction cannot travel through this one.
     */
    private val DATA_PACK_ROWS = mapOf(
        "services" to "BUILTIN",
        "offices" to "rows",
        "schools" to "rows",
        "bus-data" to "cta_lines",
        "train-fares" to "prices",
        "products" to "EGYPT_PRODUCTS_SEED",
    )

    // Server contract (server/_packs.js VERSION): 16–64 hex chars; published
    // hashes are 32. Anything else is not a version this device will fetch,
    // name a file after, or interpolate into a request URL.
    private val DOCUMENT_HASH = Regex("[a-f0-9]{16,64}")

    fun isDocumentHash(hash: String): Boolean = DOCUMENT_HASH.matches(hash)

    /**
     * Envelope gate for a document-pack body. The live API wraps the document
     * as {schemaVersion, class, version, publishedAt, document}; when that
     * wrapper is present its class and version must name exactly the pack
     * and hash being installed, or a mismatched body would be stored under
     * the manifest hash and never retried. A bare document (no wrapper)
     * stays acceptable — the per-pack validator still gates its content.
     */
    fun documentEnvelopeOk(id: String, hash: String, json: JSONObject): Boolean {
        if (json.optJSONObject("document") == null) return true
        return json.optString("class") == id &&
            json.optString("version").equals(hash, ignoreCase = true)
    }

    private fun dir(context: Context, id: String): File =
        File(context.filesDir, "datapacks/$id").apply { mkdirs() }

    private fun pointer(context: Context, id: String): File = File(dir(context, id), "current")

    /**
     * Atomically replace [target] with the fully written [temp] in the same
     * directory. The target is NEVER deleted first: deleting the pointer
     * (or a same-hash/same-version data file the pointer still names) before
     * the rename opened a window — and a crash window — with no last-good
     * version at all. POSIX rename(2), which Android's [File.renameTo]
     * performs, swaps the destination in one step: readers see the old
     * complete file or the new complete file, never a missing one, and a
     * failed rename leaves the old file untouched. Same directory only,
     * because a cross-filesystem rename is a copy, not an atomic swap.
     */
    internal fun renameOver(temp: File, target: File): Boolean =
        temp.absoluteFile.parentFile == target.absoluteFile.parentFile &&
            temp.renameTo(target)

    /** Write [bytes] whole and sync before any rename can publish them. */
    private fun writeSynced(file: File, bytes: ByteArray) {
        FileOutputStream(file).use { out ->
            out.write(bytes)
            out.flush()
            out.fd.sync()
        }
    }

    /** Installed diff version for [id], or the bundled version when none is installed. */
    fun installedVersion(context: Context, id: String): Int {
        // Unknown id: never build a path from it (dir() mkdirs what it is given).
        val bundled = pack(id)?.bundledVersion ?: return 0
        val installed = runCatching { pointer(context, id).readText().trim().toInt() }.getOrNull() ?: 0
        return maxOf(bundled, installed)
    }

    fun installedVersions(context: Context): Map<String, Int> =
        REGISTRY.associate { it.id to installedVersion(context, it.id) }

    /**
     * Text of pack [id]: the installed diff when present and parseable as
     * JSON, otherwise the bundled asset. Null only when the pack is unknown
     * or has no bundled asset (caller keeps its existing loader).
     */
    fun readText(context: Context, id: String): String? {
        val pack = pack(id) ?: return null
        // A hash install of a data pack wins over the int diff: it is the newest publish that passed the shape
        // gate, and it lives in its own pointer so the int pointer below is still the bundled-data floor.
        if (id in HASH_DATA_PACK_IDS) {
            val hash = installedDataHash(context, id)
            if (hash.isNotEmpty()) {
                val text = runCatching { File(dir(context, id), "$hash.json").readText(Charsets.UTF_8) }.getOrNull()
                if (text != null && runCatching { JSONObject(text) }.isSuccess) return text
            }
        }
        val version = runCatching { pointer(context, id).readText().trim().toInt() }.getOrNull()
        if (version != null && version > pack.bundledVersion) {
            val file = File(dir(context, id), "$version.json")
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            if (text != null && runCatching { JSONObject(text) }.isSuccess) return text
            // Corrupt install: fall through to bundled, never surface it.
        }
        val asset = pack.bundledAsset ?: return null
        return runCatching {
            context.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    /**
     * Install a hash-versioned document pack from the live pack API
     * (/api/account?action=pack_manifest + action=pack). The static
     * /data/manifest.json this updater used to read does not exist on the
     * deployment (404, verified 16 Dec), so no dashboard pack ever reached
     * a native device. Same gate as [install]: whole-pack validation first,
     * pointer flips last.
     */
    fun installDocument(context: Context, id: String, hash: String, text: String): Boolean {
        // Document packs only, and the hash becomes a filename: server-shaped
        // hex only, never a path, never a bundled pack's pointer.
        if (id !in DOCUMENT_PACK_IDS || !isDocumentHash(hash)) return false
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return false
        if (!documentEnvelopeOk(id, hash, json)) return false
        if (!PackValidators.isValid(id, json)) return false
        val directory = dir(context, id)
        val temp = File(directory, "$hash.json.tmp")
        val pointerTemp = File(directory, "current.tmp")
        val previous = runCatching { pointer(context, id).readText().trim() }.getOrNull()
        return runCatching {
            val target = File(directory, "$hash.json")
            writeSynced(temp, text.toByteArray(Charsets.UTF_8))
            // Rename OVER any existing file (same-hash reinstall included):
            // the pointer may still name this file, so it must never vanish.
            check(renameOver(temp, target)) { "rename failed" }
            writeSynced(pointerTemp, hash.toByteArray(Charsets.UTF_8))
            // The flip itself: one atomic rename over the old pointer, so
            // the last-good version stays readable until the new one is live.
            check(renameOver(pointerTemp, pointer(context, id))) { "pointer rename failed" }
            // Keep current + previous for rollback; prune older hash files so
            // years of publishes cannot accumulate in the pack folder.
            directory.listFiles()?.forEach { file ->
                val name = file.name.removeSuffix(".json")
                if (file.name.endsWith(".json") && isDocumentHash(name) &&
                    name != hash && name != previous
                ) file.delete()
            }
            true
        }.getOrElse {
            runCatching { temp.delete() }
            runCatching { pointerTemp.delete() }
            false
        }
    }

    /** Hash of the installed document pack [id], or "" when none. */
    fun installedHash(context: Context, id: String): String {
        if (id !in DOCUMENT_PACK_IDS) return ""
        // A hash may be all digits by chance; for a document pack the pointer
        // is a hash by definition, never an int version.
        return runCatching { pointer(context, id).readText().trim() }.getOrNull()
            ?.takeIf { isDocumentHash(it) } ?: ""
    }

    /** Installed diff text for [id] when present and parseable, else null (no bundled fallback). */
    fun readInstalledText(context: Context, id: String): String? {
        val pack = pack(id) ?: return null
        val pointerText = runCatching { pointer(context, id).readText().trim() }.getOrNull() ?: return null
        if (!pointerText.matches(Regex("[A-Za-z0-9_-]{1,128}"))) return null
        // Document packs: the pointer is a hash (possibly all digits), so the
        // int-version floor below must not reject it. Int packs keep the floor.
        if (id !in DOCUMENT_PACK_IDS) {
            val version = pointerText.toIntOrNull()
            if (version != null && version <= pack.bundledVersion) return null
        }
        val text = runCatching { File(dir(context, id), "$pointerText.json").readText(Charsets.UTF_8) }.getOrNull()
        return text?.takeIf { runCatching { JSONObject(it) }.isSuccess }
    }

    /**
     * Install a verified download. Returns false (and changes nothing) on
     * any failure: hash/size mismatch, unparseable JSON, or IO error.
     */
    fun install(context: Context, entry: PackEntry, bytes: ByteArray): Boolean {
        // Int-version installs never touch a document pack's hash pointer.
        if (pack(entry.id) == null || entry.id in DOCUMENT_PACK_IDS) return false
        if (!DataPackLogic.verify(entry, bytes)) return false
        val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: return false
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return false
        // Schema-validated packs install only when the whole pack validates:
        // a bad dashboard publish is rejected here, so the pointer never
        // flips and the last-good version stays live (never bundled-or-bust).
        if (!PackValidators.isValid(entry.id, json)) return false
        val directory = dir(context, entry.id)
        val temp = File(directory, "${entry.version}.json.tmp")
        val target = File(directory, "${entry.version}.json")
        val pointerTemp = File(directory, "current.tmp")
        return runCatching {
            writeSynced(temp, bytes)
            // Rename OVER any existing file (same-version reinstall
            // included): the pointer may still name it, so it must never
            // vanish from under readers.
            check(renameOver(temp, target)) { "rename failed" }
            // Pointer flips last, as one atomic rename over the old
            // pointer: readers see the old version until this line, and a
            // failure or crash before it leaves the last-good live.
            writeSynced(pointerTemp, entry.version.toString().toByteArray(Charsets.UTF_8))
            check(renameOver(pointerTemp, pointer(context, entry.id))) { "pointer rename failed" }
            // Keep the previous version file for rollback; prune anything older.
            directory.listFiles()?.forEach { file ->
                val version = file.name.removeSuffix(".json").toIntOrNull()
                if (version != null && version < entry.version - 1) file.delete()
            }
            true
        }.getOrElse {
            // Temps only: the old pointer and its data file stay untouched.
            runCatching { temp.delete() }
            runCatching { pointerTemp.delete() }
            false
        }
    }

    // ---- data packs by hash (their own pointer, never the int one) ----

    private fun dataHashPointer(context: Context, id: String): File = File(dir(context, id), "current.hash")

    /** Hash of the installed data pack [id], or "" when none is installed that way. */
    fun installedDataHash(context: Context, id: String): String {
        if (id !in HASH_DATA_PACK_IDS) return ""
        return runCatching { dataHashPointer(context, id).readText().trim() }.getOrNull()
            ?.takeIf { isDocumentHash(it) } ?: ""
    }

    /** The publish must carry the pack's own rows array; a flat rows[] document is refused, not mapped. */
    internal fun dataPackShapeOk(id: String, json: JSONObject): Boolean {
        val key = DATA_PACK_ROWS[id] ?: return false
        return json.optJSONArray(key) != null
    }

    /**
     * Rows in [json] under the pack's array, or -1 when the array is missing. Used with the bundled count so a
     * smaller publish can never replace a bigger bundled file (the "empty screen" failure, 19 Dec).
     */
    internal fun dataPackRowCount(id: String, json: JSONObject): Int {
        val key = DATA_PACK_ROWS[id] ?: return -1
        return json.optJSONArray(key)?.length() ?: -1
    }

    /** Rows in the copy baked into the APK, or -1 when the asset cannot be read. */
    private fun bundledRowCount(context: Context, id: String): Int {
        val asset = pack(id)?.bundledAsset ?: return -1
        val text = runCatching {
            context.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return -1
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return -1
        return dataPackRowCount(id, json)
    }

    /**
     * Install a data pack published by hash. Same discipline as [installDocument]: validate whole, write and
     * sync, rename over, flip the pointer last, keep the previous hash for rollback.
     */
    fun installHashData(context: Context, id: String, hash: String, text: String): Boolean {
        if (id !in HASH_DATA_PACK_IDS || !isDocumentHash(hash)) return false
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return false
        if (!dataPackShapeOk(id, json)) return false
        // Never let a thinner publish win over the bundled file: a correction-only document would blank the
        // screen. Refused and left uninstalled, so the bundled (or last-good) copy keeps rendering.
        val published = dataPackRowCount(id, json)
        val bundled = bundledRowCount(context, id)
        if (bundled >= 0 && published < bundled) return false
        if (!PackValidators.isValid(id, json)) return false
        val directory = dir(context, id)
        val temp = File(directory, "$hash.json.tmp")
        val pointerTemp = File(directory, "current.hash.tmp")
        val previous = installedDataHash(context, id)
        return runCatching {
            val target = File(directory, "$hash.json")
            writeSynced(temp, text.toByteArray(Charsets.UTF_8))
            check(renameOver(temp, target)) { "rename failed" }
            writeSynced(pointerTemp, hash.toByteArray(Charsets.UTF_8))
            check(renameOver(pointerTemp, dataHashPointer(context, id))) { "pointer rename failed" }
            directory.listFiles()?.forEach { file ->
                val name = file.name.removeSuffix(".json")
                if (file.name.endsWith(".json") && isDocumentHash(name) && name != hash && name != previous) {
                    file.delete()
                }
            }
            true
        }.getOrElse {
            runCatching { temp.delete() }
            runCatching { pointerTemp.delete() }
            false
        }
    }
}
