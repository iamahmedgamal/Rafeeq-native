package eg.rafeeq.app.community

/**
 * What an avatar value draws, decided without Compose so the broken state can be asserted instead of described.
 *
 * Three inputs, three outcomes: the profile catalog has the image for this value; the value is one of the
 * built-in avatars and has a glyph; or neither, which is a custom/studio avatar whose image this device does
 * not have (the pack never arrived) and an id no glyph table knows.
 *
 * The third case is the one that was wrong. `AvatarView` looked the value up with `getAvatarById`, which falls
 * back to `AVATARS[0]` — a cat — so a member's own photo, on a device without the pack, was drawn as somebody
 * else's animal with nothing saying so (Ahmed, 22 Dec: «الأفاتار لسه بايظ»).
 */
object AvatarFaceLogic {

    enum class Face {
        /** The catalog has the image: draw it. */
        Image,

        /** A built-in avatar: draw its glyph. */
        Glyph,

        /** No image and no built-in: a neutral person mark, never another avatar's face. */
        Placeholder,
    }

    fun face(hasImage: Boolean, builtin: Avatar?): Face = when {
        hasImage -> Face.Image
        builtin != null -> Face.Glyph
        else -> Face.Placeholder
    }
}
