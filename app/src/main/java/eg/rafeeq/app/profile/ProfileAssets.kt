package eg.rafeeq.app.profile

import org.json.JSONObject

/**
 * Studio assets and custom avatars — the two things the edit-profile sheet used to say were "NOT ported"
 * (App.jsx:610-642, src/utils/profileAssets.js, src/utils/cosmetics.js).
 *
 * Pure on purpose (no Android types): the validation, the visibility rule and the choice lists are decided
 * and unit-tested on the JVM; decoding the images and drawing them stays with the screen.
 *
 * The document is published from the dashboard as the `profileAssets` pack and the custom avatars ride the
 * `customAvatars` pack (server: PACK_DOCUMENTS). Both are the same data the web reads from
 * settings/profileAssets and settings/app, so there is one source of truth, not a second copy.
 */
object ProfileAssetsLogic {

    /** Max assets the web accepts in one document (profileAssets.js:41). */
    const val MAX_ASSETS = 12

    /** Kinds and their exact image sizes (ASSET_SIZES). */
    val SIZES: Map<String, Pair<Int, Int>> = mapOf(
        "avatar" to (128 to 128),
        "frame" to (160 to 160),
        "background" to (480 to 160),
    )

    data class StudioAsset(
        val id: String,
        val name: String,
        val kind: String,
        val access: String,
        val image: String,
        val enabled: Boolean,
        val motion: String? = null,
    ) {
        val proOnly: Boolean get() = access == "pro"
    }

    /** A custom avatar is a small JPEG the dashboard publishes; its id in a profile is the data URI itself. */
    data class CustomAvatar(val url: String, val public: Boolean)

    private val STUDIO_ID = Regex("^studio_[a-z0-9-]{1,44}$")
    private val PNG = Regex("^data:image/png;base64,iVBORw0KGgo[A-Za-z0-9+/]+={0,2}$")
    private val JPEG = Regex("^data:image/jpeg;base64,/9j/[A-Za-z0-9+/]+={0,2}$")

    fun isStudioAssetId(id: String?): Boolean = id != null && STUDIO_ID.matches(id)

    /** Legacy hasArabicIndicDigits: a name with ٠-٩ or ۰-۹ is refused, never translated. */
    fun hasArabicIndicDigits(value: String): Boolean =
        value.any { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' }

    /**
     * validAvatarImage (cosmetics.js:15): a custom avatar is a JPEG data URI under 40,000 characters.
     * The dashboard uploads these, so the app never fetches an avatar over the network.
     */
    fun validCustomAvatar(value: String?): Boolean =
        value != null && value.length <= 40000 && JPEG.matches(value)

    /**
     * validStudioImage (profileAssets.js:11): the declared kind fixes both the format and the exact pixel
     * size, checked from the image's own header rather than trusted from the document. A frame must be a
     * 160x160 PNG with an alpha channel; avatars and backgrounds are JPEG at their size.
     */
    fun validImage(value: String?, kind: String): Boolean {
        if (value == null || value.length > 60000) return false
        val size = SIZES[kind] ?: return false
        return if (kind == "frame") {
            if (!PNG.matches(value)) return false
            val bytes = decode(value) ?: return false
            bytes.size > 26 &&
                bytes[12] == 'I'.code.toByte() && bytes[13] == 'H'.code.toByte() &&
                bytes[14] == 'D'.code.toByte() && bytes[15] == 'R'.code.toByte() &&
                int(bytes, 16) == size.first && int(bytes, 20) == size.second &&
                (bytes[25].toInt() == 4 || bytes[25].toInt() == 6)
        } else {
            if (!JPEG.matches(value)) return false
            val bytes = decode(value) ?: return false
            var offset = 2
            while (offset + 8 < bytes.size) {
                if (bytes[offset].toInt() and 0xFF != 0xFF) return false
                offset += 1
                var marker = bytes[offset].toInt() and 0xFF
                offset += 1
                while (marker == 0xFF && offset < bytes.size) { marker = bytes[offset].toInt() and 0xFF; offset += 1 }
                if (offset + 1 >= bytes.size) return false
                val length = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
                if (length < 2) return false
                if (marker == 0xC0 || marker == 0xC1 || marker == 0xC2) {
                    if (offset + 6 >= bytes.size) return false
                    val height = ((bytes[offset + 3].toInt() and 0xFF) shl 8) or (bytes[offset + 4].toInt() and 0xFF)
                    val width = ((bytes[offset + 5].toInt() and 0xFF) shl 8) or (bytes[offset + 6].toInt() and 0xFF)
                    return height == size.second && width == size.first
                }
                offset += length
            }
            false
        }
    }

    private fun int(bytes: ByteArray, at: Int): Int =
        ((bytes[at].toInt() and 0xFF) shl 24) or ((bytes[at + 1].toInt() and 0xFF) shl 16) or
            ((bytes[at + 2].toInt() and 0xFF) shl 8) or (bytes[at + 3].toInt() and 0xFF)

    private fun decode(value: String): ByteArray? {
        val comma = value.indexOf(',')
        if (comma < 0) return null
        return try {
            java.util.Base64.getDecoder().decode(value.substring(comma + 1))
        } catch (e: Exception) {
            null
        }
    }

    /**
     * profileAssets(): the whole document is rejected when one row is wrong — a half-valid list would put
     * assets on screen that the server then refuses to save. Null means "no usable document".
     */
    fun studio(raw: JSONObject?): List<StudioAsset>? {
        if (raw == null || raw.optInt("schemaVersion", -1) != 1) return null
        val rows = raw.optJSONArray("assets") ?: return null
        if (rows.length() > MAX_ASSETS) return null
        val seen = HashSet<String>()
        val out = mutableListOf<StudioAsset>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: return null
            val name = (row.opt("name") as? String)?.trim()?.take(60).orEmpty()
            val id = row.opt("id") as? String
            val kind = row.opt("kind") as? String
            val access = row.opt("access") as? String
            val image = row.opt("image") as? String
            val motion = row.opt("motion") as? String
            if (name.isEmpty() || hasArabicIndicDigits(name)) return null
            if (id == null || !isStudioAssetId(id) || !seen.add(id)) return null
            if (kind == null || kind !in SIZES) return null
            if (access == null || access !in setOf("free", "pro")) return null
            if (!validImage(image, kind)) return null
            if (motion != null && !(motion == "pulse" && kind != "background")) return null
            out += StudioAsset(id, name, kind, access, image.orEmpty(), row.optBoolean("enabled", false), motion)
        }
        return out
    }

    /** visibleProfileAsset(): published, and free or the member's subscription covers it. */
    fun visibleAsset(assets: List<StudioAsset>?, id: String?, kind: String, isPro: Boolean): StudioAsset? {
        if (assets == null || id == null) return null
        return assets.firstOrNull { it.id == id && it.kind == kind && it.enabled && (!it.proOnly || isPro) }
    }

    /** The assets of one kind, in document order, for the sheet's sections. */
    fun ofKind(assets: List<StudioAsset>?, kind: String): List<StudioAsset> =
        assets?.filter { it.kind == kind && it.enabled }.orEmpty()

    /**
     * customAvatars[] from the settings document (App.jsx:1068): the published ones, plus the one this
     * member already carries so their current choice never disappears from the grid.
     */
    fun customAvatars(raw: JSONObject?): List<CustomAvatar> {
        val rows = raw?.optJSONArray("customAvatars") ?: return emptyList()
        val out = mutableListOf<CustomAvatar>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val url = row.opt("url") as? String ?: continue
            if (!validCustomAvatar(url)) continue
            out += CustomAvatar(url, row.optBoolean("public", false))
        }
        return out
    }

    fun visibleCustomAvatars(all: List<CustomAvatar>, chosen: String): List<CustomAvatar> =
        all.filter { it.public || it.url == chosen }

    /** A profile value is a studio id, a published custom avatar, or a built-in id. */
    fun kindOf(value: String?): String = when {
        value == null || value.isEmpty() -> "builtin"
        isStudioAssetId(value) -> "studio"
        validCustomAvatar(value) -> "custom"
        else -> "builtin"
    }
}
