package eg.rafeeq.app.mushaf

/**
 * Reciters: a data-driven registry. Adding a reciter is adding one row —
 * no code change, no new URL scheme.
 *
 * The 39 rows below are ported EXACTLY from `src/data/worship.js` on branch
 * `integration/dec10` (head 709b194f, commit 31 "reciters: formatted list from
 * quranicaudio and everyayah"): every row has an EveryAyah folder; 32 have a
 * whole-surah gapless file on quranicaudio, 7 do not. The model follows React:
 * `surahBase` is the quranicaudio gapless base (null when the reciter has no
 * whole-surah file — [surahAudioUrls] then returns an empty list, never a
 * fallback); `surahMirror` is the mp3quran CDN second host for the 8 reciters
 * mp3quran carries under its own CDN (RECITER_MIRRORS, checked 8 Dec 2026).
 *
 * The old 16-row table used mp3quran server bases (server13/husr, ...) and a
 * `perSurahOnly` flag for Husary muallim — both are gone: the muallim DOES have
 * per-ayah files (Husary_Muallim_128kbps, HEAD-checked live 2026-12-10, 200
 * audio/mpeg), so no reciter is per-surah-only any more; and a reciter with
 * no EveryAyah folder returns NO ayah URLs ([ayahAudioUrls] returns an empty
 * list) instead of falling back to another reciter's voice — the React rule
 * (buildEveryAyahUrls / surahAyahQueue): play the chosen voice, or nothing,
 * never a wrong voice. The old Husary fallback for unknown reciters is gone
 * too: an unknown id resolves through [LEGACY_IDS] (saved preferences from the
 * 16-row table) or to the default reciter, never to a silent substitution.
 *
 * Live HEAD checks, 2026-12-10 (curl, all 200 audio/mpeg):
 * everyayah.com/data/Husary_Muallim_128kbps/001001.mp3,
 * everyayah.com/data/Minshawy_Teacher_128kbps/001001.mp3,
 * everyayah.com/data/Sahl_Yassin_128kbps/001001.mp3,
 * everyayah.com/data/MaherAlMuaiqly128kbps/001001.mp3,
 * download.quranicaudio.com/quran/husary_muallim/001.mp3.
 * Note the Muaiqly folder is MaherAlMuaiqly128kbps, not the old
 * Maher_AlMuaiqly_64kbps the 16-row table carried.
 *
 * The full 63-reciter inventory from the reference APK lives at
 * ~/workspace/rafeeq-review/apk-quran/reciters-inventory.csv (89 audio
 * folders). To extend this registry to all 63, add one [Reciter] row per
 * person, taking the whole-surah base from the CSV's url_mp3_or_base column
 * and the EveryAyah folder from its everyayah rows. Two names in the CSV
 * are flagged uncertain in the analysis (slug `fares`, probably Fares
 * Abbad, and `mokhtasar_asmari`) — do not add those two rows until the
 * identity is confirmed; a wrong name on a reciter is worse than a
 * missing reciter.
 */
object MushafReciters {

    /**
     * One reciter entry.
     * @param surahBase whole-surah base URL (…/NNN.mp3, NNN = 001..114) on
     *   quranicaudio, or null when the reciter has no whole-surah file.
     * @param surahMirror second host for the same surah files, if any.
     * @param everyAyahFolder EveryAyah folder for per-ayah files
     *   (…/SSSAAA.mp3); null when the reciter has no per-ayah collection.
     */
    data class Reciter(
        val id: String,
        val nameAr: String,
        val surahBase: String?,
        val surahMirror: String? = null,
        val everyAyahFolder: String? = null
    )

    /** The 39 dec10 reciters, in dec10's display order. */
    val ALL: List<Reciter> = listOf(
        Reciter(
            id = "ar.husary", nameAr = "محمود خليل الحصري",
            surahBase = "https://download.quranicaudio.com/quran/mahmood_khaleel_al-husaree",,
            surahMirror = "https://cdn.mp3quran.net/audio/mahmoud-husary/r1"
            everyAyahFolder = "Husary_128kbps"
        ),
        Reciter(
            id = "ar.shaatree", nameAr = "أبو بكر الشاطري",
            surahBase = "https://download.quranicaudio.com/quran/abu_bakr_ash-shaatree",,
            surahMirror = "https://cdn.mp3quran.net/audio/abubakr-shatri/r1"
            everyAyahFolder = "Abu_Bakr_Ash-Shaatree_128kbps"
        ),
        Reciter(
            id = "ar.ahmed-ibn-ali-al-ajamy-128kbps-ketaballah-net", nameAr = "أحمد بن علي العجمي",
            surahBase = "https://download.quranicaudio.com/quran/ahmed_ibn_3ali_al-3ajamy",
            everyAyahFolder = "Ahmed_ibn_Ali_al-Ajamy_128kbps_ketaballah.net"
        ),
        Reciter(
            id = "ar.ayman-sowaid-64kbps", nameAr = "أيمن سويد",
            surahBase = null,
            everyAyahFolder = "Ayman_Sowaid_64kbps"
        ),
        Reciter(
            id = "ar.khaalid-abdullaah-al-qahtaanee-192kbps", nameAr = "خالد القحطاني",
            surahBase = "https://download.quranicaudio.com/quran/khaalid_al-qahtaanee",
            everyAyahFolder = "Khaalid_Abdullaah_al-Qahtaanee_192kbps"
        ),
        Reciter(
            id = "ar.khalefa-al-tunaiji-64kbps", nameAr = "خليفة الطنيجي",
            surahBase = null,
            everyAyahFolder = "khalefa_al_tunaiji_64kbps"
        ),
        Reciter(
            id = "ar.ghamadi-40kbps", nameAr = "سعد الغامدي",
            surahBase = "https://download.quranicaudio.com/quran/sa3d_al-ghaamidi/complete",
            everyAyahFolder = "Ghamadi_40kbps"
        ),
        Reciter(
            id = "ar.shuraym", nameAr = "سعود الشريم",
            surahBase = "https://download.quranicaudio.com/quran/sa3ood_al-shuraym",
            everyAyahFolder = "Saood_ash-Shuraym_128kbps"
        ),
        Reciter(
            id = "ar.sahl-yassin-128kbps", nameAr = "سهل ياسين",
            surahBase = "https://download.quranicaudio.com/quran/sahl_yaaseen",
            everyAyahFolder = "Sahl_Yassin_128kbps"
        ),
        Reciter(
            id = "ar.parhizgar-48kbps", nameAr = "شهريار پرهيزكار",
            surahBase = null,
            everyAyahFolder = "Parhizgar_48kbps"
        ),
        Reciter(
            id = "ar.salah-al-budair-128kbps", nameAr = "صلاح البدير",
            surahBase = "https://download.quranicaudio.com/quran/salahbudair",
            everyAyahFolder = "Salah_Al_Budair_128kbps"
        ),
        Reciter(
            id = "ar.salaah-abdulrahman-bukhatir-128kbps", nameAr = "صلاح بوخاطر",
            surahBase = "https://download.quranicaudio.com/quran/salaah_bukhaatir",
            everyAyahFolder = "Salaah_AbdulRahman_Bukhatir_128kbps"
        ),
        Reciter(
            id = "ar.abdul-basit-mujawwad-128kbps", nameAr = "عبد الباسط عبد الصمد - مجود",
            surahBase = "https://download.quranicaudio.com/quran/abdulbaset_mujawwad",
            everyAyahFolder = "Abdul_Basit_Mujawwad_128kbps"
        ),
        Reciter(
            id = "ar.abdulbasit", nameAr = "عبد الباسط عبد الصمد - مرتل",
            surahBase = "https://download.quranicaudio.com/quran/abdul_basit_murattal",,
            surahMirror = "https://cdn.mp3quran.net/audio/abdulbasit-abdulsamad/r3"
            everyAyahFolder = "Abdul_Basit_Murattal_192kbps"
        ),
        Reciter(
            id = "ar.muhsin-al-qasim-192kbps", nameAr = "عبد المحسن القاسم",
            surahBase = "https://download.quranicaudio.com/quran/abdul_muhsin_alqasim",
            everyAyahFolder = "Muhsin_Al_Qasim_192kbps"
        ),
        Reciter(
            id = "ar.sudais", nameAr = "عبدالرحمن السديس",
            surahBase = "https://download.quranicaudio.com/quran/abdurrahmaan_as-sudays",,
            surahMirror = "https://cdn.mp3quran.net/audio/abdulrahman-sudais/r1"
            everyAyahFolder = "Abdurrahmaan_As-Sudais_192kbps"
        ),
        Reciter(
            id = "ar.abdullah-basfar-192kbps", nameAr = "عبدالله بصفر",
            surahBase = "https://download.quranicaudio.com/quran/abdullaah_basfar",
            everyAyahFolder = "Abdullah_Basfar_192kbps"
        ),
        Reciter(
            id = "ar.ali-jaber-64kbps", nameAr = "عبدالله علي جابر - ستديو",
            surahBase = "https://download.quranicaudio.com/quran/abdullaah_alee_jaabir_studio",
            everyAyahFolder = "Ali_Jaber_64kbps"
        ),
        Reciter(
            id = "ar.abdullaah-3awwaad-al-juhaynee-128kbps", nameAr = "عبدالله عواد الجهني",
            surahBase = "https://download.quranicaudio.com/quran/abdullaah_3awwaad_al-juhaynee",
            everyAyahFolder = "Abdullaah_3awwaad_Al-Juhaynee_128kbps"
        ),
        Reciter(
            id = "ar.aziz-alili-128kbps", nameAr = "عزيز عليلي",
            surahBase = "https://download.quranicaudio.com/quran/aziz_alili",
            everyAyahFolder = "aziz_alili_128kbps"
        ),
        Reciter(
            id = "ar.hudhaify-128kbps", nameAr = "علي عبدالرحمن الحذيفي",
            surahBase = "https://download.quranicaudio.com/quran/huthayfi",
            everyAyahFolder = "Hudhaify_128kbps"
        ),
        Reciter(
            id = "ar.fares-abbad-64kbps", nameAr = "فارس عباد",
            surahBase = "https://download.quranicaudio.com/quran/fares",
            everyAyahFolder = "Fares_Abbad_64kbps"
        ),
        Reciter(
            id = "ar.karim-mansoori-40kbps", nameAr = "كريم منصوري",
            surahBase = null,
            everyAyahFolder = "Karim_Mansoori_40kbps"
        ),
        Reciter(
            id = "ar.muaiqly", nameAr = "ماهر المعيقلي",
            surahBase = "https://download.quranicaudio.com/quran/maher_256",,
            surahMirror = "https://cdn.mp3quran.net/audio/maher-muaiqly/r1"
            everyAyahFolder = "MaherAlMuaiqly128kbps"
        ),
        Reciter(
            id = "ar.muhammad-ayyoub-128kbps", nameAr = "محمد أيوب",
            surahBase = "https://download.quranicaudio.com/quran/muhammad_ayyoob",
            everyAyahFolder = "Muhammad_Ayyoub_128kbps"
        ),
        Reciter(
            id = "ar.mohammad-al-tablaway-128kbps", nameAr = "محمد الطبلاوي",
            surahBase = "https://download.quranicaudio.com/quran/mohammad_altablawi",
            everyAyahFolder = "Mohammad_al_Tablaway_128kbps"
        ),
        Reciter(
            id = "ar.muhammad-jibreel-128kbps", nameAr = "محمد جبريل",
            surahBase = "https://download.quranicaudio.com/quran/muhammad_jibreel/complete",
            everyAyahFolder = "Muhammad_Jibreel_128kbps"
        ),
        Reciter(
            id = "ar.minshawi", nameAr = "محمد صديق المنشاوي",
            surahBase = "https://download.quranicaudio.com/quran/muhammad_siddeeq_al-minshaawee",,
            surahMirror = "https://cdn.mp3quran.net/audio/muhammad-minshawi/r1"
            everyAyahFolder = "Minshawy_Murattal_128kbps"
        ),
        Reciter(
            id = "ar.minshawy-teacher-128kbps", nameAr = "محمد صديق المنشاوي (معلم)",
            surahBase = null,
            everyAyahFolder = "Minshawy_Teacher_128kbps"
        ),
        Reciter(
            id = "ar.minshawy-mujawwad-192kbps", nameAr = "محمد صديق المنشاوي - مجود",
            surahBase = "https://download.quranicaudio.com/quran/minshawi_mujawwad",
            everyAyahFolder = "Minshawy_Mujawwad_192kbps"
        ),
        Reciter(
            id = "ar.muhammad-abdulkareem-128kbps", nameAr = "محمد عبدالكريم",
            surahBase = "https://download.quranicaudio.com/quran/muhammad_abdulkareem",
            everyAyahFolder = "Muhammad_AbdulKareem_128kbps"
        ),
        Reciter(
            id = "ar.husary-128kbps-mujawwad", nameAr = "محمود خليل الحصري (مجوّد)",
            surahBase = null,
            everyAyahFolder = "Husary_128kbps_Mujawwad"
        ),
        Reciter(
            id = "ar.husary-muallim-128kbps", nameAr = "محمود خليل الحصري (معلم)",
            surahBase = "https://download.quranicaudio.com/quran/husary_muallim",
            everyAyahFolder = "Husary_Muallim_128kbps"
        ),
        Reciter(
            id = "ar.alafasy", nameAr = "مشاري راشد العفاسي",
            surahBase = "https://download.quranicaudio.com/quran/mishaari_raashid_al_3afaasee",,
            surahMirror = "https://cdn.mp3quran.net/audio/mishary-alafasy/r1"
            everyAyahFolder = "Alafasy_128kbps"
        ),
        Reciter(
            id = "ar.mustafa-ismail-48kbps", nameAr = "مصطفى إسماعيل",
            surahBase = "https://download.quranicaudio.com/quran/mostafa_ismaeel",
            everyAyahFolder = "Mustafa_Ismail_48kbps"
        ),
        Reciter(
            id = "ar.nabil-rifa3i-48kbps", nameAr = "نبيل الرفاعي",
            surahBase = "https://download.quranicaudio.com/quran/nabil_rifa3i",
            everyAyahFolder = "Nabil_Rifa3i_48kbps"
        ),
        Reciter(
            id = "ar.hani-rifai-192kbps", nameAr = "هاني الرفاعي",
            surahBase = "https://download.quranicaudio.com/quran/rifai",
            everyAyahFolder = "Hani_Rifai_192kbps"
        ),
        Reciter(
            id = "ar.dussary", nameAr = "ياسر الدوسري",
            surahBase = "https://download.quranicaudio.com/quran/yasser_ad-dussary",,
            surahMirror = "https://cdn.mp3quran.net/audio/yasser-dosari/r1"
            everyAyahFolder = "Yasser_Ad-Dussary_128kbps"
        ),
        Reciter(
            id = "ar.yaser-salamah-128kbps", nameAr = "ياسر سلامة",
            surahBase = null,
            everyAyahFolder = "Yaser_Salamah_128kbps"
        )
    )

    /**
     * Saved reciter ids from the old 16-row table, mapped to their dec10 ids,
     * so a preference stored before this port keeps working instead of silently
     * switching the person to another voice.
     */
    private val LEGACY_IDS: Map<String, String> = mapOf(
        "ar.hudhaify" to "ar.hudhaify-128kbps",
        "ar.jibreel" to "ar.muhammad-jibreel-128kbps",
        "ar.ayyoub" to "ar.muhammad-ayyoub-128kbps",
        "ar.tablawi" to "ar.mohammad-al-tablaway-128kbps",
        "ar.ghamdi" to "ar.ghamadi-40kbps",
        "ar.basfar" to "ar.abdullah-basfar-192kbps",
        "ar.husary-muallim" to "ar.husary-muallim-128kbps"
    )

    private const val EVERYAYAH_BASE = "https://everyayah.com/data"
    private const val EVERYAYAH_MIRROR = "https://mirrors.quranicaudio.com/everyayah"

    fun byId(id: String): Reciter? =
        ALL.find { it.id == id } ?: LEGACY_IDS[id]?.let { ALL.find { r -> r.id == it } }

    fun default(): Reciter = ALL.first()

    private fun pad3(n: Int): String = n.coerceIn(1, 999).toString().padStart(3, '0')

    /** [primary, ...mirrors] for one whole surah. Port of surahAudioUrls: empty when
     * this reciter has no whole-surah file — never a fallback. */
    fun surahAudioUrls(reciter: Reciter, surah: Int): List<String> {
        val base = reciter.surahBase ?: return emptyList()
        val n = pad3(surah.coerceIn(1, 114))
        return listOfNotNull(
            "$base/$n.mp3",
            reciter.surahMirror?.let { "$it/$n.mp3" }
        )
    }

    /**
     * [primary, mirror] per-ayah URLs for one ayah. Port of
     * buildEveryAyahUrls: empty when the reciter has no EveryAyah folder —
     * the chosen voice, or nothing, never another reciter's ayah file and
     * never the whole-surah file in place of an ayah.
     */
    fun ayahAudioUrls(reciter: Reciter, surah: Int, ayah: Int): List<String> {
        val folder = reciter.everyAyahFolder ?: return emptyList()
        val code = "${pad3(surah)}${pad3(ayah)}.mp3"
        return listOf(
            "$EVERYAYAH_BASE/$folder/$code",
            "$EVERYAYAH_MIRROR/$folder/$code"
        )
    }
}
