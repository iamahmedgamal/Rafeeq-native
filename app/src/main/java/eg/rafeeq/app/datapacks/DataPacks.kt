package eg.rafeeq.app.datapacks

import android.content.Context
import org.json.JSONObject
import java.io.File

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

    private fun dir(context: Context, id: String): File =
        File(context.filesDir, "datapacks/$id").apply { mkdirs() }

    private fun pointer(context: Context, id: String): File = File(dir(context, id), "current")

    /** Installed diff version for [id], or the bundled version when none is installed. */
    fun installedVersion(context: Context, id: String): Int {
        val bundled = pack(id)?.bundledVersion ?: 0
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
        if (pack(id) == null || hash.isBlank()) return false
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return false
        if (!PackValidators.isValid(id, json)) return false
        val directory = dir(context, id)
        return runCatching {
            val temp = File(directory, "$hash.json.tmp")
            val target = File(directory, "$hash.json")
            temp.writeText(text, Charsets.UTF_8)
            if (target.exists()) target.delete()
            check(temp.renameTo(target)) { "rename failed" }
            val pointerTemp = File(directory, "current.tmp")
            pointerTemp.writeText(hash)
            val pointerFile = pointer(context, id)
            if (pointerFile.exists()) pointerFile.delete()
            check(pointerTemp.renameTo(pointerFile)) { "pointer rename failed" }
            true
        }.getOrElse { false }
    }

    /** Hash of the installed document pack [id], or "" when none. */
    fun installedHash(context: Context, id: String): String =
        runCatching { pointer(context, id).readText().trim() }.getOrNull()
            ?.takeIf { it.isNotEmpty() && it.toIntOrNull() == null } ?: ""

    /** Installed diff text for [id] when present and parseable, else null (no bundled fallback). */
    fun readInstalledText(context: Context, id: String): String? {
        val pack = pack(id) ?: return null
        val pointerText = runCatching { pointer(context, id).readText().trim() }.getOrNull() ?: return null
        val version = pointerText.toIntOrNull()
        if (version != null && version <= pack.bundledVersion) return null
        val text = runCatching { File(dir(context, id), "$pointerText.json").readText(Charsets.UTF_8) }.getOrNull()
        return text?.takeIf { runCatching { JSONObject(it) }.isSuccess }
    }

    /**
     * Install a verified download. Returns false (and changes nothing) on
     * any failure: hash/size mismatch, unparseable JSON, or IO error.
     */
    fun install(context: Context, entry: PackEntry, bytes: ByteArray): Boolean {
        if (pack(entry.id) == null) return false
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
        return runCatching {
            temp.writeBytes(bytes)
            if (target.exists()) target.delete()
            check(temp.renameTo(target)) { "rename failed" }
            // Pointer flips last: readers see the old version until this line.
            val pointerTemp = File(directory, "current.tmp")
            pointerTemp.writeText(entry.version.toString())
            val pointerFile = pointer(context, entry.id)
            if (pointerFile.exists()) pointerFile.delete()
            check(pointerTemp.renameTo(pointerFile)) { "pointer rename failed" }
            // Keep the previous version file for rollback; prune anything older.
            directory.listFiles()?.forEach { file ->
                val version = file.name.removeSuffix(".json").toIntOrNull()
                if (version != null && version < entry.version - 1) file.delete()
            }
            true
        }.getOrElse {
            runCatching { temp.delete() }
            false
        }
    }
}
