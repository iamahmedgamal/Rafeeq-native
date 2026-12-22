package eg.rafeeq.app

import eg.rafeeq.app.community.AvatarGlyphs
import eg.rafeeq.app.community.CommunityData
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every avatar the picker advertises must be drawable.
 *
 * `AvatarView` draws `AvatarGlyphs.SHAPES[shape]` and silently falls back to `__default` when the shape has no
 * glyph, so a listed avatar with no artwork shows up as somebody else's face and nothing says so (Ahmed, 22 Dec:
 * «الأفاتار لسه بايظ»). This is the guard: add an avatar to `CommunityData.AVATARS` without its glyph and the
 * suite goes red instead of the picker going quiet.
 */
class AvatarGlyphCoverageTest {

    @Test
    fun everyAdvertisedShapeHasAGlyph() {
        val missing = CommunityData.AVATARS.filter { !AvatarGlyphs.has(it.shape) }
            .map { "${it.id}=${it.shape}" }
        assertTrue("avatars listed in the picker with no glyph in AvatarGlyphs: $missing", missing.isEmpty())
    }
}
