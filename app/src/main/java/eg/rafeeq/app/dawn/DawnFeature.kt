package eg.rafeeq.app.dawn

/**
 * Whether the Fajr alarm is on sale yet.
 *
 * The wiring (card, switch, scheduler, receiver) reached `main` on 28 Dec, but the verification ladder - the camera,
 * the on-device model and the maths puzzle that replaced the reference photo - is still on its own branch. A card
 * that asks for camera and exact-alarm permissions and then leads to a check nobody has seen is worse than no card
 * at all, so the entry point stays behind this flag until the ladder lands.
 *
 * [CARD_VISIBLE] is turned on in the very commit that merges the ladder tree, not in a follow-up: a flag that is
 * flipped later is a build that ships half a feature, which is the failure this flag exists to prevent. A version
 * of the release workflow already shipped once with a number nobody checked (28 Dec, REL #88), so the protection is
 * in the code and not in anyone's attention.
 */
object DawnFeature {

    /** The Fajr alarm's card on the worship screen. Off until the verification ladder is in the same tree. */
    const val CARD_VISIBLE = false
}
