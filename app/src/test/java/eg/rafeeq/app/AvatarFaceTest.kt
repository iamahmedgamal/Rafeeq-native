package eg.rafeeq.app

import eg.rafeeq.app.community.AvatarFaceLogic
import eg.rafeeq.app.community.AvatarFaceLogic.Face
import eg.rafeeq.app.community.CommunityData
import eg.rafeeq.app.community.CommunityProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The broken avatar, reproduced and then closed.
 *
 * Ahmed, 22 Dec: «الأفاتار لسه بايظ» on his own account page. The glyph table was complete, so the cause was the
 * other path: `AvatarView` resolved the stored value with `getAvatarById`, which falls back to `AVATARS[0]`.
 * A custom avatar is stored as its own JPEG data URI and a studio avatar as a `studio_…` id; neither is in
 * `AVATARS`, so both resolved to av_1 — a cat — and a member whose picture this device did not have was drawn
 * as somebody else's animal with nothing saying so.
 *
 * These tests pin the three outcomes and, in the first one, pin the old fallback so the reason stays visible.
 */
class AvatarFaceTest {

    private val customAvatar = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAA=="

    @Test
    fun aCustomAvatarWithNoImageIsNotDrawnAsTheFirstBuiltin() {
        // The old lookup, still used by the picker where the choice really is among built-ins.
        assertEquals("the fallback that caused the bug", "av_1", CommunityProfile.getAvatarById(customAvatar).id)
        // The header's lookup is allowed to miss, and the miss has its own face.
        assertNull(CommunityProfile.avatarOrNull(customAvatar))
        assertEquals(Face.Placeholder, AvatarFaceLogic.face(hasImage = false, builtin = CommunityProfile.avatarOrNull(customAvatar)))
    }

    @Test
    fun aStudioAvatarWithNoImageIsAPlaceholder() {
        assertNull(CommunityProfile.avatarOrNull("studio_face"))
        assertEquals(Face.Placeholder, AvatarFaceLogic.face(hasImage = false, builtin = CommunityProfile.avatarOrNull("studio_face")))
    }

    @Test
    fun anEmptyOrMissingValueIsAPlaceholder() {
        assertNull(CommunityProfile.avatarOrNull(null))
        assertNull(CommunityProfile.avatarOrNull(""))
        assertEquals(Face.Placeholder, AvatarFaceLogic.face(hasImage = false, builtin = null))
    }

    @Test
    fun aBuiltinAvatarDrawsItsGlyph() {
        val fox = CommunityProfile.avatarOrNull("av_5")
        assertNotNull(fox)
        assertEquals("fox", fox!!.shape)
        assertEquals(Face.Glyph, AvatarFaceLogic.face(hasImage = false, builtin = fox))
    }

    @Test
    fun anImageWinsOverTheGlyph() {
        val cat = CommunityProfile.avatarOrNull("av_1")
        assertEquals(Face.Image, AvatarFaceLogic.face(hasImage = true, builtin = cat))
    }

    @Test
    fun everyBuiltinAvatarStillResolves() {
        val unresolved = CommunityData.AVATARS.filter { CommunityProfile.avatarOrNull(it.id) == null }.map { it.id }
        assertTrue("built-in avatars must resolve: $unresolved", unresolved.isEmpty())
    }
}
