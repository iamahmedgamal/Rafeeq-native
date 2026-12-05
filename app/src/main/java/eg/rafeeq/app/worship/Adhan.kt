package eg.rafeeq.app.worship

/**
 * The adhan a user can choose, and the record of where its audio came from.
 *
 * What the app shipped with is a short chime per prayer: five bundled mp3s of about five seconds, played as the
 * notification channel sound. That is the default here and stays the default, because it is what legacy does and
 * because a five second chime at Fajr is a notification, not a broadcast.
 *
 * The recording below is the real adhan, offered as an opt-in. It is not bundled: 1.2 MB for one recitation, and
 * fetched once, then played from the cache so a Fajr adhan does not depend on the network at 5am.
 *
 * Source record, read from the file's own page and the Commons API rather than a summary:
 *   page    https://commons.wikimedia.org/wiki/File:Beautiful_adhan.ogg
 *   file    https://upload.wikimedia.org/wikipedia/commons/b/b0/Beautiful_adhan.ogg
 *   licence CC0 1.0 Universal Public Domain Dedication (LicenseShortName "CC0")
 *   author  Adam-synagda, own work, dated 2022-04-29, description "Adhan."
 *   1,229,032 bytes, Ogg Vorbis, 2 min 34 s.
 * CC0 asks for neither attribution nor a note that it was changed. Both are recorded here so the next person does
 * not have to go looking, and the app shows the licence line where the user picks it.
 */
data class Muezzin(
    val id: String,
    val name: String,
    val url: String,
    val licence: String,
    val licenceUrl: String
) {
    val cacheName: String get() = "adhan-$id.ogg"
}

object Adhan {
    /** The legacy muezzin id, which in this app means the short bundled chime: no recitation at all. */
    const val CHIME_ONLY = "cairo_abdulbasit"

    val RECORDING = Muezzin(
        id = "adhan-cc0-1",
        name = "أذان كامل (٢:٣٤)",
        url = "https://upload.wikimedia.org/wikipedia/commons/b/b0/Beautiful_adhan.ogg",
        licence = "CC0 1.0, modified",
        licenceUrl = "https://commons.wikimedia.org/wiki/File:Beautiful_adhan.ogg"
    )

    /** One entry today, by design: nothing joins it until its licence has been read the same way. */
    val MUEZZINS = listOf(RECORDING)

    fun byId(id: String?): Muezzin? = MUEZZINS.firstOrNull { it.id == id }

    /** True when the user picked a recitation rather than the shipped chime. */
    fun isRecording(choice: String?): Boolean = byId(choice) != null

    /** What the row shows for a stored choice. */
    fun label(choice: String?): String = byId(choice)?.name ?: "تنبيه قصير"

    /**
     * What to play for a choice: the cached file first so a downloaded adhan never waits on the network, then the
     * source. Empty for the chime, which is a resource rather than a url.
     */
    fun urlsFor(choice: String?, cachedPath: String?): List<String> {
        val m = byId(choice) ?: return emptyList()
        return listOfNotNull(cachedPath?.let { "file://$it" }, m.url)
    }
}
