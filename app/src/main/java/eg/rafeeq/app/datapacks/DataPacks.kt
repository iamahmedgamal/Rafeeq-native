package eg.rafeeq.app.datapacks

import android.content.Context
import android.util.Log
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
        // Partial content overlay; the floor is each screen’s bundled record, never a replacement catalogue.
        Pack("appContent", null),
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
        // Dashboard-editable rows (Ahmed rule): bus lines/fares and products
        // update as pack diffs, never a new build. Bundled assets are the
        // floor; loaders read through readText (PackLoaders).
        // Train fares are not a pack: they come per class per segment from ENR's
        // own booking answer (EnrApi), never from a stored table.
        Pack("bus-data", "data/bus-data.json"),
        // v2: the verdict file is now the generated union (6,670 rows, three states) instead of the 375-row
        // seed, so a dashboard diff installed against v1 must not shadow it.
        Pack("products", "data/products.json", bundledVersion = 2),
        // Verdicts only, keyed by gtin: the one part of the catalogue that changes daily. Ahmed (21 Dec): a verdict
        // edited on the dashboard must reach the app without a build — «نعدّل من الداشبورد وما نعطّلش اللانش». No
        // bundled asset: the merged catalogue is the floor, and an absent pack leaves every row exactly as it is.
        Pack("productVerdicts", null),
        // transitData ships in res/raw (a build-specific id, not an asset path), so this row carries no bundled
        // asset: a dashboard publish installs as a document and the loader falls back to res/raw when none has.
        Pack("transitData", null),
        // The office table (1,145 offices) is the kind of data that changes without an app release, so it is a
        // document pack too: the loader reads the installed document first and the asset the APK carries as its
        // floor. Main asked for exactly this on 19 Dec — «ولو المسار بيسمح يتحدّث من غير بناء، ده الأفضل».
        Pack("officesData", "data/offices-data.json"),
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
    val DOCUMENT_PACK_IDS: Set<String> = setOf(
        "prayerCard", "cardTemplates",
        // services and transitData are published by the dashboard as hash-versioned documents, and until they were
        // named here the publish reached the server and stopped: the updater only installs ids in this set, so every
        // data update since 12 December was fetched, verified and dropped (main, 19 Dec). Their loaders read through
        // readInstalledText, which understands the hash pointer.
        //
        // profileAssets and customAvatars were named here and are NOT in the live manifest (checked 19 Dec:
        // appContent, prayerCard, brandReference, services, cardTemplates, transitData), so the app was waiting for
        // two publishes that never come while dropping the two that do. They are out of the set.
        "services", "transitData", "officesData", "appContent", "productVerdicts",
        // 29 Dec 2026: the server publishes brandReference and the site reads it (packClient.js, a six-hour TTL), and this
        // set did not name it - so the publish reached the server and stopped here.
        //
        // What this line does NOT do: no Kotlin reads a brandReference pack yet (checked 29 Dec: the only mention of
        // the id in app/src/main is this comment). Naming it here means the app fetches and installs the document;
        // the brand a screen draws still comes from the bundled assets until something reads it. So the brand still
        // will not change on the app when it changes on the web - that needs a reader, not an id.
        "brandReference",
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
        if (installed <= bundled) return bundled
        return if (readInstalledText(context, id) != null) installed else bundled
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
    @Synchronized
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
            if (id == "appContent") AppContentStore.installed()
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

    /** A matching pointer alone is not an installation: the referenced document must exist and validate. */
    fun hasUsableDocument(context: Context, id: String, hash: String): Boolean {
        if (!isDocumentHash(hash) || installedHash(context, id) != hash) return false
        val text = readInstalledText(context, id) ?: return false
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return false
        return documentEnvelopeOk(id, hash, json) && PackValidators.isValid(id, json)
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
     * Overlay an installed pack on the bundled copy instead of replacing it.
     *
     * Run 50536283102, shot 45-lrt-tab: the LRT calculator drew no line chips and no route at all. The
     * screen was not broken - an installed transitData pack did not carry LRT_AND_MONORAIL, and
     * TransitRepo read the pack INSTEAD of res/raw, so the three networks the APK ships with vanished at
     * runtime and the two fields kept the defaults typed in the code. A pack that is older than the
     * build it lands on must never be able to empty a screen.
     *
     * Rule (main's decision, 19 Dec): the installed pack wins for every top-level key it carries, and
     * the bundled copy fills every key it does not. Keys the pack dropped are logged as a warning, so a
     * thin publish is visible in the log instead of passing silently.
     */
    fun mergeInstalledText(bundled: String, installed: String?, id: String = ""): String {
        if (installed.isNullOrBlank()) return bundled
        val base = runCatching { JSONObject(bundled) }.getOrNull() ?: return installed
        val over = runCatching { JSONObject(installed) }.getOrNull() ?: return bundled
        val missing = mutableListOf<String>()
        deepMerge(base, over, "", missing)
        if (missing.isNotEmpty()) {
            runCatching {
                Log.w("DataPacks", "pack '$id' is missing keys the bundled copy has, kept from the bundle: $missing")
            }
        }
        return base.toString()
    }

    /**
     * Overlay one JSON object on another, element by element.
     *
     * Key-level replacement is not enough: a pack that carries METRO_LINES with two lines would delete the
     * other lines, and that is the same failure as a pack that dropped the key - a screen losing data it
     * ships with. So objects merge key by key all the way down; the pack wins wherever it actually has a
     * value, and the bundle fills every key it does not. Arrays and scalars are the pack's when present.
     * Keys the pack is missing are collected (dotted path) for the warning.
     */
    private fun deepMerge(base: JSONObject, over: JSONObject, path: String, missing: MutableList<String>) {
        val baseKeys = base.keys()
        while (baseKeys.hasNext()) {
            val k = baseKeys.next()
            if (!over.has(k) || over.isNull(k)) missing += if (path.isEmpty()) k else "$path.$k"
        }
        val overKeys = over.keys()
        while (overKeys.hasNext()) {
            val k = overKeys.next()
            val o = over.opt(k)
            val b = base.opt(k)
            if (o is JSONObject && b is JSONObject) {
                deepMerge(b, o, if (path.isEmpty()) k else "$path.$k", missing)
            } else if (o != null && !over.isNull(k)) {
                base.put(k, o)
            }
        }
    }

    /**
     * Install a verified download. Returns false (and changes nothing) on
     * any failure: hash/size mismatch, unparseable JSON, or IO error.
     */
    @Synchronized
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
}
