package eg.rafeeq.app.mushaf

/**
 * Reciters: a data-driven registry. Adding a reciter is adding one row —
 * no code change, no new URL scheme.
 *
 * The 16 rows below are ported EXACTLY from
 * ~/workspace/rafeeq-phase1/src/data/worship.js (RECITERS, RECITER_URLS,
 * RECITER_MIRRORS, EVERYAYAH_FOLDERS, surahAudioUrls, buildEveryAyahUrls).
 * The primary/mirror audio URLs in Phase 1 were HEAD-checked live on
 * 2026-12-08/09; re-verified in this task for two samples on 2026-12-09:
 * everyayah.com/data/Alafasy_128kbps/001001.mp3 (206 audio/mpeg) and
 * download.quranicaudio.com/quran/sa3ood_al-shuraym/001.mp3 (206 audio/mpeg).
 *
 * The full 63-reciter inventory from the reference APK lives at
 * ~/workspace/rafeeq-review/apk-quran/reciters-inventory.csv (89 audio
 * folders). To extend this registry to all 63, add one [Reciter] row per
 * person, taking the primary base from the CSV's url_mp3_or_base column
 * and the EveryAyah folder from its everyayah rows. Two names in the CSV
 * are flagged uncertain in the analysis (slug `fares`, probably Fares
 * Abbad, and `mokhtasar_asmari`) — do not add those two rows until the
 * identity is confirmed; a wrong name on a reciter is worse than a
 * missing reciter.
 *
 * Husary muallim (teacher) limitation — documented, not hidden: the
 * quranicaudio "generated" muallim collection serves ONE FILE PER SURAH
 * (NNN.mp3), not per ayah. [Reciter.perSurahOnly] marks this. A tap on
 * an ayah with muallim selected plays the whole surah in the teacher's
 * voice from the start — it must NEVER silently fall back to the murattal
 * Husary folder, which would play a different recitation from the one
 * the person chose (Phase 1 buildEveryAyahUrls rule, kept here).
 */
object MushafReciters {

    /**
     * One reciter entry.
     * @param surahBase primary per-surah base URL (…/NNN.mp3, NNN = 001..114).
     * @param surahMirror second host for the same surah files, if any.
     * @param everyAyahFolder EveryAyah folder for per-ayah files
     *   (…/SSSAAA.mp3); null when the reciter has no per-ayah collection.
     * @param perSurahOnly true only for Husary muallim: no per-ayah files
     *   exist, play the surah file instead (see class doc).
     */
    data class Reciter(
        val id: String,
        val nameAr: String,
        val surahBase: String,
        val surahMirror: String? = null,
        val everyAyahFolder: String? = null,
        val perSurahOnly: Boolean = false
    )

    /** The 16 Phase 1 reciters, in Phase 1's display order. */
    val ALL_16: List<Reciter> = listOf(
        Reciter(
            id = "ar.husary", nameAr = "محمود خليل الحصري (مرتل — مناسب للتعليم)",
            surahBase = "https://server13.mp3quran.net/husr",
            surahMirror = "https://cdn.mp3quran.net/audio/mahmoud-husary/r1",
            everyAyahFolder = "Husary_128kbps"
        ),
        Reciter(
            id = "ar.husary-muallim", nameAr = "محمود خليل الحصري (معلّم — كلمة كلمة، للحفظ)",
            surahBase = "https://download.quranicaudio.com/quran/generated/husary_muallim",
            surahMirror = null,
            everyAyahFolder = null,
            perSurahOnly = true
        ),
        Reciter(
            id = "ar.minshawi", nameAr = "محمد صديق المنشاوي (مرتل)",
            surahBase = "https://server10.mp3quran.net/minsh",
            surahMirror = "https://cdn.mp3quran.net/audio/muhammad-minshawi/r1",
            everyAyahFolder = "Minshawy_Murattal_128kbps"
        ),
        Reciter(
            id = "ar.abdulbasit", nameAr = "عبد الباسط عبد الصمد (مرتل)",
            surahBase = "https://server7.mp3quran.net/basit",
            surahMirror = "https://cdn.mp3quran.net/audio/abdulbasit-abdulsamad/r3",
            everyAyahFolder = "Abdul_Basit_Murattal_192kbps"
        ),
        Reciter(
            id = "ar.alafasy", nameAr = "مشاري راشد العفاسي (مرتل)",
            surahBase = "https://server8.mp3quran.net/afs",
            surahMirror = "https://cdn.mp3quran.net/audio/mishary-alafasy/r1",
            everyAyahFolder = "Alafasy_128kbps"
        ),
        Reciter(
            id = "ar.muaiqly", nameAr = "ماهر المعيقلي (مرتل)",
            surahBase = "https://server12.mp3quran.net/maher",
            surahMirror = "https://cdn.mp3quran.net/audio/maher-muaiqly/r1",
            everyAyahFolder = "Maher_AlMuaiqly_64kbps"
        ),
        Reciter(
            id = "ar.sudais", nameAr = "عبد الرحمن السديس (مرتل)",
            surahBase = "https://server11.mp3quran.net/sds",
            surahMirror = "https://cdn.mp3quran.net/audio/abdulrahman-sudais/r1",
            everyAyahFolder = "Abdurrahmaan_As-Sudais_192kbps"
        ),
        Reciter(
            id = "ar.shuraym", nameAr = "سعود الشريم (مرتل)",
            surahBase = "https://cdn.mp3quran.net/audio/saud-shuraim/r1",
            surahMirror = "https://download.quranicaudio.com/quran/sa3ood_al-shuraym",
            everyAyahFolder = "Saood_ash-Shuraym_128kbps"
        ),
        Reciter(
            id = "ar.hudhaify", nameAr = "علي الحذيفي (مرتل)",
            surahBase = "https://cdn.mp3quran.net/audio/ali-hudhaifi/r1",
            surahMirror = "https://mirrors.quranicaudio.com/qurancomplex/ali_hudhayfi",
            everyAyahFolder = "Hudhaify_128kbps"
        ),
        Reciter(
            id = "ar.jibreel", nameAr = "محمد جبريل (مرتل)",
            surahBase = "https://cdn.mp3quran.net/audio/muhammad-jibreel/r1",
            surahMirror = "https://download.quranicaudio.com/quran/muhammad_jibreel/complete/reencoded",
            everyAyahFolder = "Muhammad_Jibreel_128kbps"
        ),
        Reciter(
            id = "ar.ayyoub", nameAr = "محمد أيوب (مرتل)",
            surahBase = "https://cdn.mp3quran.net/audio/muhammad-ayyub/r1",
            surahMirror = "https://download.quranicaudio.com/quran/muhammad_ayyoob",
            everyAyahFolder = "Muhammad_Ayyoub_128kbps"
        ),
        Reciter(
            id = "ar.tablawi", nameAr = "محمد الطبلاوي (مرتل)",
            surahBase = "https://cdn.mp3quran.net/audio/muhammad-tablawi/r1",
            surahMirror = "https://download.quranicaudio.com/quran/mohammad_altablawi",
            everyAyahFolder = "Mohammad_al_Tablaway_128kbps"
        ),
        Reciter(
            id = "ar.ghamdi", nameAr = "سعد الغامدي (مرتل)",
            surahBase = "https://cdn.mp3quran.net/audio/saad-ghamdi/r1",
            surahMirror = "https://download.quranicaudio.com/quran/sa3d_al-ghaamidi/complete/128kbps",
            everyAyahFolder = "Ghamadi_40kbps"
        ),
        Reciter(
            id = "ar.basfar", nameAr = "عبد الله بصفر (مرتل)",
            surahBase = "https://cdn.mp3quran.net/audio/abdullah-basfar/r1",
            surahMirror = "https://download.quranicaudio.com/quran/abdullaah_basfar",
            everyAyahFolder = "Abdullah_Basfar_192kbps"
        ),
        Reciter(
            id = "ar.dussary", nameAr = "ياسر الدوسري (مرتل)",
            surahBase = "https://server11.mp3quran.net/yasser",
            surahMirror = "https://cdn.mp3quran.net/audio/yasser-dosari/r1",
            everyAyahFolder = "Yasser_Ad-Dussary_128kbps"
        ),
        Reciter(
            id = "ar.shaatree", nameAr = "أبو بكر الشاطري (مرتل)",
            surahBase = "https://server11.mp3quran.net/shatri",
            surahMirror = "https://cdn.mp3quran.net/audio/abubakr-shatri/r1",
            everyAyahFolder = "Abu_Bakr_Ash-Shaatree_128kbps"
        )
    )

    private const val EVERYAYAH_BASE = "https://everyayah.com/data"
    private const val EVERYAYAH_MIRROR = "https://mirrors.quranicaudio.com/everyayah"

    fun byId(id: String): Reciter? = ALL_16.find { it.id == id }

    fun default(): Reciter = ALL_16.first()

    private fun pad3(n: Int): String = n.coerceIn(1, 999).toString().padStart(3, '0')

    /** [primary, ...mirrors] for one whole surah. Port of surahAudioUrls. */
    fun surahAudioUrls(reciter: Reciter, surah: Int): List<String> {
        val n = pad3(surah.coerceIn(1, 114))
        return listOfNotNull(
            "${reciter.surahBase}/$n.mp3",
            reciter.surahMirror?.let { "$it/$n.mp3" }
        )
    }

    /**
     * [primary, mirror] per-ayah URLs for one ayah. Port of
     * buildEveryAyahUrls — including the muallim rule: a per-surah-only
     * reciter returns its SURAH file, never another reciter's ayah file.
     * A reciter with no EveryAyah folder falls back to its surah file too
     * (same rule: play the chosen voice, or nothing — never a wrong voice).
     */
    fun ayahAudioUrls(reciter: Reciter, surah: Int, ayah: Int): List<String> {
        if (reciter.perSurahOnly || reciter.everyAyahFolder == null) {
            return surahAudioUrls(reciter, surah)
        }
        val code = "${pad3(surah)}${pad3(ayah)}.mp3"
        return listOf(
            "$EVERYAYAH_BASE/${reciter.everyAyahFolder}/$code",
            "$EVERYAYAH_MIRROR/${reciter.everyAyahFolder}/$code"
        )
    }
}
