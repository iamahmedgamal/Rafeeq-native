package parity.profile

import eg.rafeeq.app.profile.ProfileAssetsLogic
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * src/utils/profileAssets.js and src/utils/cosmetics.js: the studio document, the custom-avatar rule and the
 * visibility rule. The images below are built byte by byte so the header checks are proven against the real
 * offsets the legacy reads, not against a picture that happens to pass.
 */
class ProfileAssetsTest {

    private fun png(width: Int, height: Int, colorType: Int): String {
        val out = mutableListOf<Byte>()
        out += listOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A).map { it.toByte() }   // signature
        out += listOf(0, 0, 0, 13).map { it.toByte() }                                     // IHDR length
        out += "IHDR".map { it.code.toByte() }
        out += listOf(width shr 24 and 0xFF, width shr 16 and 0xFF, width shr 8 and 0xFF, width and 0xFF).map { it.toByte() }
        out += listOf(height shr 24 and 0xFF, height shr 16 and 0xFF, height shr 8 and 0xFF, height and 0xFF).map { it.toByte() }
        out += listOf(8, colorType, 0, 0, 0).map { it.toByte() }
        out += listOf(0, 0, 0, 0).map { it.toByte() }
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray())
    }

    private fun jpeg(width: Int, height: Int): String {
        val out = mutableListOf<Byte>()
        out += listOf(0xFF, 0xD8, 0xFF, 0xC0).map { it.toByte() }
        out += listOf(0, 17).map { it.toByte() }                                            // segment length
        out += listOf(8).map { it.toByte() }                                                // precision
        out += listOf(height shr 8 and 0xFF, height and 0xFF).map { it.toByte() }
        out += listOf(width shr 8 and 0xFF, width and 0xFF).map { it.toByte() }
        out += listOf(3, 1, 0x22, 0, 2, 0x11, 1, 3, 0x11, 1, 0, 0, 0, 0).map { it.toByte() }
        return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(out.toByteArray())
    }

    private fun asset(id: String, kind: String, image: String, access: String = "free", name: String = "أصل", enabled: Boolean = true, motion: String? = null): JSONObject =
        JSONObject().put("id", id).put("name", name).put("kind", kind).put("access", access).put("image", image)
            .put("enabled", enabled).also { if (motion != null) it.put("motion", motion) }

    private fun doc(vararg rows: JSONObject): JSONObject =
        JSONObject().put("schemaVersion", 1).put("assets", org.json.JSONArray(rows.toList()))

    @Test
    fun aStudioIdIsStudioUnderscoreAndNothingElse() {
        assertTrue(ProfileAssetsLogic.isStudioAssetId("studio_nile-frame"))
        assertFalse(ProfileAssetsLogic.isStudioAssetId("av_1"))
        assertFalse(ProfileAssetsLogic.isStudioAssetId("studio_"))
        assertFalse(ProfileAssetsLogic.isStudioAssetId("studio_BIG"))
        assertFalse(ProfileAssetsLogic.isStudioAssetId(null))
    }

    @Test
    fun theImageMustBeTheExactSizeAndFormatItsKindDeclares() {
        assertTrue(ProfileAssetsLogic.validImage(png(160, 160, 6), "frame"))
        assertFalse("a frame without alpha is refused", ProfileAssetsLogic.validImage(png(160, 160, 2), "frame"))
        assertFalse("a frame at another size is refused", ProfileAssetsLogic.validImage(png(128, 128, 6), "frame"))
        assertFalse("a JPEG is not a frame", ProfileAssetsLogic.validImage(jpeg(160, 160), "frame"))
        assertTrue(ProfileAssetsLogic.validImage(jpeg(128, 128), "avatar"))
        assertFalse(ProfileAssetsLogic.validImage(jpeg(480, 160), "avatar"))
        assertTrue(ProfileAssetsLogic.validImage(jpeg(480, 160), "background"))
        assertFalse(ProfileAssetsLogic.validImage("https://example.test/a.jpg", "avatar"))
    }

    @Test
    fun aCustomAvatarIsASmallJpegDataUri() {
        assertTrue(ProfileAssetsLogic.validCustomAvatar(jpeg(64, 64)))
        assertFalse(ProfileAssetsLogic.validCustomAvatar("https://example.test/avatar"))
        assertFalse(ProfileAssetsLogic.validCustomAvatar(null))
    }

    @Test
    fun theWholeDocumentIsRejectedWhenOneRowIsWrong() {
        val good = doc(asset("studio_a", "avatar", jpeg(128, 128)), asset("studio_b", "frame", png(160, 160, 6), access = "pro"))
        val parsed = ProfileAssetsLogic.studio(good)
        assertEquals(2, parsed?.size)
        assertEquals("studio_b", parsed?.get(1)?.id)
        assertTrue(parsed?.get(1)?.proOnly == true)

        assertNull("a wrong image size rejects the document", ProfileAssetsLogic.studio(doc(asset("studio_a", "avatar", jpeg(480, 160)))))
        assertNull("an unknown kind rejects it", ProfileAssetsLogic.studio(doc(asset("studio_a", "sticker", jpeg(128, 128)))))
        assertNull("a duplicate id rejects it", ProfileAssetsLogic.studio(doc(asset("studio_a", "avatar", jpeg(128, 128)), asset("studio_a", "avatar", jpeg(128, 128)))))
        assertNull("an Arabic-Indic digit in the name rejects it", ProfileAssetsLogic.studio(doc(asset("studio_a", "avatar", jpeg(128, 128), name = "صورة ١"))))
        assertNull("motion on a background rejects it", ProfileAssetsLogic.studio(doc(asset("studio_a", "background", jpeg(480, 160), motion = "pulse"))))
        assertNull("a bad access value rejects it", ProfileAssetsLogic.studio(doc(asset("studio_a", "avatar", jpeg(128, 128), access = "vip"))))
        assertNull("no document is null, not empty", ProfileAssetsLogic.studio(null))
    }

    @Test
    fun moreThanTwelveAssetsIsRefused() {
        val rows = (1..13).map { asset("studio_a$it", "avatar", jpeg(128, 128)) }
        assertNull(ProfileAssetsLogic.studio(doc(*rows.toTypedArray())))
    }

    @Test
    fun aProAssetIsVisibleOnlyToProAndOnlyWhilePublished() {
        val assets = ProfileAssetsLogic.studio(doc(
            asset("studio_free", "avatar", jpeg(128, 128)),
            asset("studio_pro", "frame", png(160, 160, 6), access = "pro"),
            asset("studio_off", "avatar", jpeg(128, 128), enabled = false),
        ))!!
        assertEquals("studio_free", ProfileAssetsLogic.visibleAsset(assets, "studio_free", "avatar", false)?.id)
        assertNull(ProfileAssetsLogic.visibleAsset(assets, "studio_pro", "frame", false))
        assertEquals("studio_pro", ProfileAssetsLogic.visibleAsset(assets, "studio_pro", "frame", true)?.id)
        assertNull("an unpublished asset is never shown", ProfileAssetsLogic.visibleAsset(assets, "studio_off", "avatar", true))
        assertNull("the kind must match", ProfileAssetsLogic.visibleAsset(assets, "studio_free", "frame", true))
    }

    @Test
    fun customAvatarsKeepThePublicOnesAndTheChosenOne() {
        val cfg = JSONObject().put("customAvatars", org.json.JSONArray(listOf(
            JSONObject().put("url", jpeg(64, 64)).put("public", true),
            JSONObject().put("url", jpeg(65, 65)).put("public", false),
            JSONObject().put("url", "https://example.test/x.jpg").put("public", true),
        )))
        val all = ProfileAssetsLogic.customAvatars(cfg)
        assertEquals("the http entry is dropped", 2, all.size)
        val chosen = jpeg(65, 65)
        assertEquals(2, ProfileAssetsLogic.visibleCustomAvatars(all, chosen).size)
        assertEquals(1, ProfileAssetsLogic.visibleCustomAvatars(all, "av_1").size)
    }

    @Test
    fun aProfileValueIsClassifiedForRendering() {
        assertEquals("studio", ProfileAssetsLogic.kindOf("studio_nile"))
        assertEquals("custom", ProfileAssetsLogic.kindOf(jpeg(64, 64)))
        assertEquals("builtin", ProfileAssetsLogic.kindOf("av_1"))
        assertEquals("builtin", ProfileAssetsLogic.kindOf(""))
        assertEquals("builtin", ProfileAssetsLogic.kindOf(null))
    }
}
