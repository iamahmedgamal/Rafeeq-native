package eg.rafeeq.app.profile

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import eg.rafeeq.app.datapacks.DataPacks
import org.json.JSONObject

/**
 * The studio assets and custom avatars this device has, decoded once and shared through
 * [LocalProfileCatalog] so any avatar on any screen can draw them without every call site carrying them.
 *
 * Both documents are dashboard publishes that arrive as document packs (server: PACK_DOCUMENTS), the same
 * settings documents the web reads — one source of truth, not a second copy. A device that has never
 * received a publish gets [EMPTY] and every screen draws exactly what it drew before.
 */
class ProfileCatalog(
    val assets: List<ProfileAssetsLogic.StudioAsset> = emptyList(),
    val customAvatars: List<ProfileAssetsLogic.CustomAvatar> = emptyList(),
) {
    private val decoded = HashMap<String, ImageBitmap?>()

    fun ofKind(kind: String): List<ProfileAssetsLogic.StudioAsset> = ProfileAssetsLogic.ofKind(assets, kind)

    /** For the sheet: an asset the member may pick (published, and free or covered by the subscription). */
    fun visible(id: String?, kind: String, isPro: Boolean): ProfileAssetsLogic.StudioAsset? =
        ProfileAssetsLogic.visibleAsset(assets, id, kind, isPro)

    fun customAvatarsFor(chosen: String): List<ProfileAssetsLogic.CustomAvatar> =
        ProfileAssetsLogic.visibleCustomAvatars(customAvatars, chosen)

    /**
     * The image behind a profile value, or null when the value is a built-in glyph.
     *
     * Rendering is not the place to re-check the subscription: the server refused any save whose studio
     * asset was unpublished or not covered, so a value that reached a profile is one the member owns, and
     * a community post shows its author's avatar the same way for every viewer.
     */
    fun image(id: String?, kind: String): ImageBitmap? {
        if (id.isNullOrEmpty()) return null
        val data = when (ProfileAssetsLogic.kindOf(id)) {
            "studio" -> assets.firstOrNull { it.id == id && it.kind == kind && it.enabled }?.image
            "custom" -> if (kind == "avatar") id else null
            else -> null
        } ?: return null
        return decoded.getOrPut(data) { decode(data) }
    }

    private fun decode(dataUri: String): ImageBitmap? = runCatching {
        val comma = dataUri.indexOf(',')
        if (comma < 0) return@runCatching null
        val bytes = Base64.decode(dataUri.substring(comma + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()

    companion object {
        val EMPTY = ProfileCatalog()

        /** Both packs, or whatever part of them is installed; never throws, never blocks on the network. */
        fun load(context: Context): ProfileCatalog {
            val studio = runCatching {
                ProfileAssetsLogic.studio(document(context, "profileAssets"))
            }.getOrNull()
            val custom = runCatching {
                ProfileAssetsLogic.customAvatars(document(context, "customAvatars"))
            }.getOrNull()
            return ProfileCatalog(studio.orEmpty(), custom.orEmpty())
        }

        /** The installed document, unwrapped when the API stored it inside its {document: …} envelope. */
        private fun document(context: Context, id: String): JSONObject? {
            val text = DataPacks.readInstalledText(context, id) ?: return null
            val json = runCatching { JSONObject(text) }.getOrNull() ?: return null
            return json.optJSONObject("document") ?: json
        }
    }
}

val LocalProfileCatalog = staticCompositionLocalOf { ProfileCatalog.EMPTY }
