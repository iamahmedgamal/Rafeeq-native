package eg.rafeeq.app.cards

import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * The daily card deck (item 10, 2026-12-09): one devotional card a day — a dua, an ayah or
 * advice — never a service or fee card. Generated from
 * native/parity/legacy/src/data/dailyCardDeck.js by /tmp/gen_dailycards.mjs — regenerate
 * from the mirror instead of hand-editing.
 *
 * Rotation is a port of the React dailyCardRotation.js: the pool caps 4 cards per source,
 * families interleave so no family runs twice in a row, every 5th day is a devotional (ayah)
 * card, and the pick is computed from the calendar day alone — today is never yesterday's
 * card, and a card returns only after the cycle ends. The tile renders title + body
 * with the kind label and short attribution from DailyCardLabel (dua: book + number,
 * ayah: surah:ayah, advice: the not-a-hadith guard); the full `source` with its link
 * stays data for the Sources page.
 *
 * 2026-12-10 duas audit («تدقيق الأدعية والأذكار في رفيق», §6): every dua card now
 * carries book + number + sunnah.com link in `source` (audit §2); the 2 incomplete texts
 * were completed (§3: dua-afw-afiya, dua-salawat); the 6 weak/munkar cards were replaced
 * with the audit's alternatives (§4, same ids); dua-hamm-hazan is unified on the Bukhari
 * 6369 text («ضلع الدين وغلبة الرجال») instead of the Abu Dawud 1555 text. Hand-updated
 * together with the mirror (native/parity/legacy/src/data/dailyCardDeck.js) — keep the two
 * in sync; the /tmp generator named above is not in the repo.
 *
 * 2026-12-11 verification pass: every one of the 40 dua sources was re-checked against the
 * cited page and now carries book + number + grade + link in `source`. Six bodies were
 * corrected to the wording of their cited narration (dua-afw, dua-afw-afiya, dua-hamm-hazan,
 * dua-ilman-nafian, dua-ighfir-warhamni, dua-sayyid-istighfar) and dua-hayy-qayyum was
 * re-sourced: Tirmidhi 3524 does not carry its second half, and the narration that does
 * (an-Nasa'i, as-Sunan al-Kubra 10405 / al-Bazzar 6368) is hasan per al-Albani, Silsilat
 * al-Sahiha 227. dua-hamm-hazan now reads the Bukhari 6369 wording, the same text as the
 * web deck's r_hamm. Four cards are hasan, and their `source` line says hasan — never
 * collapsed into "sahih": dua-hayy-qayyum, dua-ilman-nafian, dua-afini-badani,
 * dua-rahmatak-arju.
 *
 * i18n-exempt: data — title/body/source are the devotional source texts
 * themselves (the dua/ayah wording and its citation), not UI chrome. Never
 * wrap them in tr() or count them as untranslated strings: translating the
 * body would replace the sourced text. The kind label shown on the tile is
 * translated in DailyCardLabel.
 * Guard: scripts/pre-push-check.py section 6.
 */
data class DailyCard(
    val id: String,
    val title: String,
    val body: String,
    val kind: String, // dua | devotional (ayah) | advice
    val palette: String, // nile | sand | sea | night
    val source: String, // full citation + link for the Sources page; the tile shows its short form
    // سطر المصدر اللي بيتطبع على صورة الكارت، جاي من البطاقة المنشورة نفسها (attribution في
    // settings/cardTemplates). فاضي = التطبيق يستخدم قاعدة DailyCardLabel زي الأول.
    val attribution: String? = null,
)

object DailyCardDeck {
    private const val SOURCE_CAP = 4
    private const val DEVOTIONAL_EVERY = 5
    private const val PERSONAL_EVERY = 14

    val DECK: List<DailyCard> = listOf(
        DailyCard(id = "dua-afw", title = "دعاء العفو", body = "اللَّهُمَّ إِنَّكَ عَفُوٌّ كَرِيمٌ تُحِبُّ الْعَفْوَ فَاعْفُ عَنِّي", kind = "dua", palette = "nile", source = "سنن الترمذي 3513 — صحيح (دار السلام) — https://sunnah.com/tirmidhi:3513"),
        DailyCard(id = "dua-aini", title = "دعاء الاستعانة", body = "اللَّهُمَّ أَعِنِّي عَلَى ذِكْرِكَ وَشُكْرِكَ وَحُسْنِ عِبَادَتِكَ", kind = "dua", palette = "sand", source = "سنن أبي داود 1522 — صحيح (الألباني) — https://sunnah.com/abudawud:1522"),
        DailyCard(id = "dua-hayy-qayyum", title = "دعاء الحي القيوم", body = "يَا حَيُّ يَا قَيُّومُ بِرَحْمَتِكَ أَسْتَغِيثُ أَصْلِحْ لِي شَأْنِي كُلَّهُ وَلَا تَكِلْنِي إِلَى نَفْسِي طَرْفَةَ عَيْنٍ", kind = "dua", palette = "sea", source = "النسائي في السنن الكبرى 10405، والبزار 6368 — حسن الإسناد (الألباني، السلسلة الصحيحة 227)"),
        DailyCard(id = "dua-subhan-azim", title = "تسبيح العظمة", body = "سُبْحَانَ اللهِ وَبِحَمْدِهِ، سُبْحَانَ اللهِ الْعَظِيمِ", kind = "dua", palette = "night", source = "صحيح البخاري 6682 — صحيح — https://sunnah.com/bukhari:6682"),
        DailyCard(id = "dua-la-hawla", title = "لا حول ولا قوة", body = "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللهِ", kind = "dua", palette = "nile", source = "صحيح البخاري 6384 — صحيح — https://sunnah.com/bukhari:6384"),
        DailyCard(id = "quran-2-152", title = "ذكر وشكر", body = "فَٱذْكُرُونِىٓ أَذْكُرْكُمْ وَٱشْكُرُوا۟ لِى وَلَا تَكْفُرُونِ", kind = "devotional", palette = "sand", source = "https://quran.com/2/152"),
        DailyCard(id = "dua-afw-afiya", title = "دعاء العفو والعافية", body = "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَافِيَةَ فِي الدُّنْيَا وَالْآخِرَةِ، اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَفْوَ وَالْعَافِيَةَ فِي دِينِي وَدُنْيَايَ وَأَهْلِي وَمَالِي، اللَّهُمَّ اسْتُرْ عَوْرَاتِي وَآمِنْ رَوْعَاتِي، اللَّهُمَّ احْفَظْنِي مِنْ بَيْنِ يَدَيَّ وَمِنْ خَلْفِي وَعَنْ يَمِينِي وَعَنْ شِمَالِي وَمِنْ فَوْقِي، وَأَعُوذُ بِعَظَمَتِكَ أَنْ أُغْتَالَ مِنْ تَحْتِي", kind = "dua", palette = "sea", source = "سنن أبي داود 5074 — صحيح (الألباني) — https://sunnah.com/abudawud:5074"),
        DailyCard(id = "dua-istighfar", title = "استغفار وتوبة", body = "رَبِّ اغْفِرْ لِي وَتُبْ عَلَيَّ إِنَّكَ أَنْتَ التَّوَّابُ الرَّحِيمُ", kind = "dua", palette = "night", source = "سنن أبي داود 1516 — صحيح (الألباني) — https://sunnah.com/abudawud:1516"),
        DailyCard(id = "dua-salawat", title = "الصلاة على النبي", body = "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ وَعَلَى آلِ مُحَمَّدٍ كَمَا صَلَّيْتَ عَلَى إِبْرَاهِيمَ وَعَلَى آلِ إِبْرَاهِيمَ إِنَّكَ حَمِيدٌ مَجِيدٌ، اللَّهُمَّ بَارِكْ عَلَى مُحَمَّدٍ وَعَلَى آلِ مُحَمَّدٍ كَمَا بَارَكْتَ عَلَى إِبْرَاهِيمَ وَعَلَى آلِ إِبْرَاهِيمَ إِنَّكَ حَمِيدٌ مَجِيدٌ", kind = "dua", palette = "nile", source = "صحيح البخاري 3370 — صحيح — https://sunnah.com/bukhari:3370"),
        DailyCard(id = "dua-hamm-hazan", title = "دعاء الهم والحزن", body = "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْهَمِّ وَالْحَزَنِ، وَالْعَجْزِ وَالْكَسَلِ، وَالْجُبْنِ وَالْبُخْلِ، وَضَلَعِ الدَّيْنِ وَغَلَبَةِ الرِّجَالِ", kind = "dua", palette = "sand", source = "صحيح البخاري 6369 — صحيح — https://sunnah.com/bukhari:6369"),
        DailyCard(id = "dua-bismillah-ladhi", title = "دعاء الحفظ", body = "بِسْمِ اللهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ", kind = "dua", palette = "sea", source = "سنن أبي داود 5088 — صحيح (الألباني) — https://sunnah.com/abudawud:5088"),
        DailyCard(id = "quran-3-139", title = "لا تهن", body = "وَلَا تَهِنُوا۟ وَلَا تَحْزَنُوا۟ وَأَنتُمُ ٱلْأَعْلَوْنَ إِن كُنتُم مُّؤْمِنِينَ", kind = "devotional", palette = "night", source = "https://quran.com/3/139"),
        DailyCard(id = "dua-kalimat-tammat", title = "كلمات الله التامات", body = "أَعُوذُ بِكَلِمَاتِ اللهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ", kind = "dua", palette = "nile", source = "صحيح مسلم 2708 — صحيح — https://sunnah.com/muslim:2708"),
        DailyCard(id = "dua-tasbih-arba", title = "التسبيح الأربع", body = "سُبْحَانَ اللهِ وَالْحَمْدُ لِلَّهِ وَلَا إِلَهَ إِلَّا اللهُ وَاللهُ أَكْبَرُ", kind = "dua", palette = "sand", source = "صحيح مسلم 2695 — صحيح — https://sunnah.com/muslim:2695"),
        DailyCard(id = "dua-ilman-nafian", title = "دعاء العلم النافع", body = "سَلُوا اللَّهَ عِلْمًا نَافِعًا، وَتَعَوَّذُوا بِاللَّهِ مِنْ عِلْمٍ لَا يَنْفَعُ", kind = "dua", palette = "sea", source = "سنن ابن ماجه 3843، وأخرجه ابن حبان في صحيحه (82) — حسن (دار السلام)، إسناده حسن (الأرناؤوط) — https://sunnah.com/ibnmajah:3843"),
        DailyCard(id = "dua-muqallib-qulub", title = "تثبيت القلب", body = "يَا مُقَلِّبَ الْقُلُوبِ ثَبِّتْ قَلْبِي عَلَى دِينِكَ", kind = "dua", palette = "night", source = "سنن الترمذي 2140 — صحيح (الألباني، صحيح الأدب المفرد 527) — https://sunnah.com/tirmidhi:2140"),
        DailyCard(id = "dua-halal-haram", title = "دعاء الحلال والغنى", body = "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْفَقْرِ وَالْقِلَّةِ وَالذِّلَّةِ، وَأَعُوذُ بِكَ مِنْ أَنْ أَظْلِمَ أَوْ أُظْلَمَ", kind = "dua", palette = "nile", source = "سنن أبي داود 1544 — صحيح (الألباني) — https://sunnah.com/abudawud:1544"),
        DailyCard(id = "quran-6-17", title = "الخير والضر بيد الله", body = "وَإِن يَمْسَسْكَ ٱللَّهُ بِضُرٍّ فَلَا كَاشِفَ لَهُۥٓ إِلَّا هُوَ ۖ وَإِن يَمْسَسْكَ بِخَيْرٍ فَهُوَ عَلَىٰ كُلِّ شَىْءٍ قَدِيرٌ", kind = "devotional", palette = "sand", source = "https://quran.com/6/17"),
        DailyCard(id = "dua-huda-tuqa", title = "دعاء الهدى والتقى", body = "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْهُدَى وَالتُّقَى وَالْعَفَافَ وَالْغِنَى", kind = "dua", palette = "sea", source = "صحيح مسلم 2721 — صحيح — https://sunnah.com/muslim:2721"),
        DailyCard(id = "dua-ati-nafsi", title = "تزكية النفس", body = "اللَّهُمَّ آتِ نَفْسِي تَقْوَاهَا وَزَكِّهَا أَنتَ خَيْرُ مَن زَكَّاهَا أَنتَ وَلِيُّهَا وَمَوْلَاهَا", kind = "dua", palette = "night", source = "صحيح مسلم 2722 — صحيح — https://sunnah.com/muslim:2722"),
        DailyCard(id = "dua-barik-rizq", title = "دعاء البركة في الرزق", body = "اللَّهُمَّ رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً، وَفِي الْآخِرَةِ حَسَنَةً، وَقِنَا عَذَابَ النَّارِ", kind = "dua", palette = "nile", source = "صحيح البخاري 6389 — صحيح — https://sunnah.com/bukhari:6389"),
        DailyCard(id = "dua-hamd-taam", title = "حمد الطعام", body = "الْحَمْدُ لِلَّهِ كَثِيرًا طَيِّبًا مُبَارَكًا فِيهِ، غَيْرَ مَكْفِيٍّ، وَلَا مُوَدَّعٍ، وَلَا مُسْتَغْنًى عَنْهُ، رَبَّنَا", kind = "dua", palette = "sand", source = "صحيح البخاري 5458 — صحيح — https://sunnah.com/bukhari:5458"),
        DailyCard(id = "dua-ihdini-saddidni", title = "دعاء الهداية والسداد", body = "اللَّهُمَّ اهْدِنِي وَسَدِّدْنِي", kind = "dua", palette = "sea", source = "صحيح مسلم 2725 — صحيح — https://sunnah.com/muslim:2725"),
        DailyCard(id = "quran-13-28", title = "طمأنينة الذكر", body = "ٱلَّذِينَ ءَامَنُوا۟ وَتَطْمَئِنُّ قُلُوبُهُم بِذِكْرِ ٱللَّهِ ۗ أَلَا بِذِكْرِ ٱللَّهِ تَطْمَئِنُّ ٱلْقُلُوبُ", kind = "devotional", palette = "night", source = "https://quran.com/13/28"),
        DailyCard(id = "dua-jannah-nar", title = "دعاء الجنة", body = "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْجَنَّةَ وَأَعُوذُ بِكَ مِنَ النَّارِ", kind = "dua", palette = "nile", source = "سنن أبي داود 792 — صحيح (الألباني) — https://sunnah.com/abudawud:792"),
        DailyCard(id = "dua-ighfir-dhanbi", title = "دعاء غفران الذنب", body = "اللَّهُمَّ اغْفِرْ لِي ذَنْبِي كُلَّهُ دِقَّهُ وَجِلَّهُ وَأَوَّلَهُ وَآخِرَهُ وَعَلَانِيَتَهُ وَسِرَّهُ", kind = "dua", palette = "sand", source = "صحيح مسلم 483 — صحيح — https://sunnah.com/muslim:483"),
        DailyCard(id = "dua-zalamtu-nafsi", title = "دعاء الظلم والتوبة", body = "اللَّهُمَّ إِنِّي ظَلَمْتُ نَفْسِي ظُلْمًا كَثِيرًا وَلَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنتَ فَاغْفِرْ لِي مَغْفِرَةً مِنْ عِنْدِكَ وَارْحَمْنِي إِنَّكَ أَنتَ الْغَفُورُ الرَّحِيمُ", kind = "dua", palette = "sea", source = "صحيح البخاري 834 — صحيح — https://sunnah.com/bukhari:834"),
        DailyCard(id = "dua-anta-salam", title = "دعاء السلام", body = "اللَّهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْإِكْرَامِ", kind = "dua", palette = "night", source = "صحيح مسلم 592 — صحيح — https://sunnah.com/muslim:592"),
        DailyCard(id = "dua-la-mani", title = "دعاء المنع والعطاء", body = "اللَّهُمَّ لَا مَانِعَ لِمَا أَعْطَيْتَ وَلَا مُعْطِيَ لِمَا مَنَعْتَ وَلَا يَنْفَعُ ذَا الْجَدِّ مِنْكَ الْجَدُّ", kind = "dua", palette = "nile", source = "صحيح البخاري 844 — صحيح — https://sunnah.com/bukhari:844"),
        DailyCard(id = "quran-17-35", title = "الكيل والميزان", body = "وَأَوْفُوا۟ ٱلْكَيْلَ إِذَا كِلْتُمْ وَزِنُوا۟ بِٱلْقِسْطَاسِ ٱلْمُسْتَقِيمِ ۚ ذَٰلِكَ خَيْرٌ وَأَحْسَنُ تَأْوِيلًا", kind = "devotional", palette = "sand", source = "https://quran.com/17/35"),
        DailyCard(id = "dua-subhan-adad", title = "تسبيح بعدد الخلق", body = "سُبْحَانَ اللهِ وَبِحَمْدِهِ عَدَدَ خَلْقِهِ وَرِضَا نَفْسِهِ وَزِنَةَ عَرْشِهِ وَمِدَادَ كَلِمَاتِهِ", kind = "dua", palette = "sea", source = "صحيح مسلم 2726 — صحيح — https://sunnah.com/muslim:2726"),
        DailyCard(id = "dua-afini-badani", title = "دعاء العافية", body = "اللَّهُمَّ عَافِنِي فِي بَدَنِي، اللَّهُمَّ عَافِنِي فِي سَمْعِي، اللَّهُمَّ عَافِنِي فِي بَصَرِي، لَا إِلَهَ إِلَّا أَنتَ", kind = "dua", palette = "night", source = "سنن أبي داود 5090 — حسن الإسناد (الألباني) — https://sunnah.com/abudawud:5090"),
        DailyCard(id = "dua-zawal-nimatik", title = "دعاء دوام النعمة", body = "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنْ زَوَالِ نِعْمَتِكَ وَتَحَوُّلِ عَافِيَتِكَ وَفُجَاءَةِ نِقْمَتِكَ وَجَمِيعِ سَخَطِكَ", kind = "dua", palette = "nile", source = "صحيح مسلم 2739 — صحيح — https://sunnah.com/muslim:2739"),
        DailyCard(id = "dua-rahmatak-arju", title = "دعاء الرحمة والإصلاح", body = "اللَّهُمَّ رَحْمَتَكَ أَرْجُو فَلَا تَكِلْنِي إِلَى نَفْسِي طَرْفَةَ عَيْنٍ وَأَصْلِحْ لِي شَأْنِي كُلَّهُ لَا إِلَهَ إِلَّا أَنتَ", kind = "dua", palette = "sand", source = "سنن أبي داود 5090 — حسن الإسناد (الألباني) — https://sunnah.com/abudawud:5090"),
        DailyCard(id = "dua-ilman-la-yanfau", title = "دعاء قلب خاشع", body = "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنْ عِلْمٍ لَا يَنْفَعُ وَمِنْ قَلْبٍ لَا يَخْشَعُ وَمِنْ نَفْسٍ لَا تَشْبَعُ وَمِنْ دَعْوَةٍ لَا يُسْتَجَابُ لَهَا", kind = "dua", palette = "sea", source = "صحيح مسلم 2722 — صحيح — https://sunnah.com/muslim:2722"),
        DailyCard(id = "quran-29-69", title = "المجاهدة", body = "وَٱلَّذِينَ جَـٰهَدُوا۟ فِينَا لَنَهْدِيَنَّهُمْ سُبُلَنَا ۚ وَإِنَّ ٱللَّهَ لَمَعَ ٱلْمُحْسِنِينَ", kind = "devotional", palette = "night", source = "https://quran.com/29/69"),
        DailyCard(id = "dua-aslih-dini", title = "دعاء صلاح الدين والدنيا", body = "اللَّهُمَّ أَصْلِحْ لِي دِينِي الَّذِي هُوَ عِصْمَةُ أَمْرِي وَأَصْلِحْ لِي دُنْيَايَ الَّتِي فِيهَا مَعَاشِي وَأَصْلِحْ لِي آخِرَتِي الَّتِي فِيهَا مَعَادِي وَاجْعَلِ الْحَيَاةَ زِيَادَةً لِي فِي كُلِّ خَيْرٍ وَاجْعَلِ الْمَوْتَ رَاحَةً لِي مِنْ كُلِّ شَرٍّ", kind = "dua", palette = "nile", source = "صحيح مسلم 2720 — صحيح — https://sunnah.com/muslim:2720"),
        DailyCard(id = "dua-shar-ma-amiltu", title = "دعاء شر ما عملت", body = "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنْ شَرِّ مَا عَمِلْتُ وَمِنْ شَرِّ مَا لَمْ أَعْمَلْ", kind = "dua", palette = "sand", source = "صحيح مسلم 2716 — صحيح — https://sunnah.com/muslim:2716"),
        DailyCard(id = "dua-ighfir-warhamni", title = "دعاء المغفرة والرزق", body = "اللَّهُمَّ اغْفِرْ لِي وَارْحَمْنِي وَاهْدِنِي وَارْزُقْنِي", kind = "dua", palette = "sea", source = "صحيح مسلم 2697 — صحيح — https://sunnah.com/muslim:2697"),
        DailyCard(id = "dua-qini-adhabak", title = "دعاء يوم البعث", body = "اللَّهُمَّ قِنِي عَذَابَكَ يَوْمَ تَبْعَثُ عِبَادَكَ", kind = "dua", palette = "night", source = "سنن أبي داود 5045 — صحيح (الألباني) — https://sunnah.com/abudawud:5045"),
        DailyCard(id = "dua-bismik-amut", title = "دعاء النوم", body = "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا", kind = "dua", palette = "nile", source = "صحيح البخاري 6324 — صحيح — https://sunnah.com/bukhari:6324"),
        DailyCard(id = "quran-33-21", title = "أسوة حسنة", body = "لَّقَدْ كَانَ لَكُمْ فِى رَسُولِ ٱللَّهِ أُسْوَةٌ حَسَنَةٌ لِّمَن كَانَ يَرْجُوا۟ ٱللَّهَ وَٱلْيَوْمَ ٱلْـَٔاخِرَ وَذَكَرَ ٱللَّهَ كَثِيرًا", kind = "devotional", palette = "sand", source = "https://quran.com/33/21"),
        DailyCard(id = "dua-hamd-ahyana", title = "حمد الاستيقاظ", body = "الْحَمْدُ لِلَّهِ الَّذِي أَحْيَانَا بَعْدَ مَا أَمَاتَنَا وَإِلَيْهِ النُّشُورُ", kind = "dua", palette = "sea", source = "صحيح البخاري 6312 — صحيح — https://sunnah.com/bukhari:6312"),
        DailyCard(id = "dua-raditu-billah", title = "دعاء الرضا", body = "اللَّهُمَّ إِنِّي أَسْأَلُكَ مِنَ الْخَيْرِ كُلِّهِ عَاجِلِهِ وَآجِلِهِ مَا عَلِمْتُ مِنْهُ وَمَا لَمْ أَعْلَمْ، وَأَعُوذُ بِكَ مِنَ الشَّرِّ كُلِّهِ عَاجِلِهِ وَآجِلِهِ مَا عَلِمْتُ مِنْهُ وَمَا لَمْ أَعْلَمْ، اللَّهُمَّ إِنِّي أَسْأَلُكَ مِنْ خَيْرِ مَا سَأَلَكَ عَبْدُكَ وَنَبِيُّكَ، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا عَاذَ بِهِ عَبْدُكَ وَنَبِيُّكَ، اللَّهُمَّ إِنِّي أَسْأَلُكَ الْجَنَّةَ وَمَا قَرَّبَ إِلَيْهَا مِنْ قَوْلٍ أَوْ عَمَلٍ، وَأَعُوذُ بِكَ مِنَ النَّارِ وَمَا قَرَّبَ إِلَيْهَا مِنْ قَوْلٍ أَوْ عَمَلٍ، وَأَسْأَلُكَ أَنْ تَجْعَلَ كُلَّ قَضَاءٍ قَضَيْتَهُ لِي خَيْرًا", kind = "dua", palette = "night", source = "سنن ابن ماجه 3846 — صحيح (دار السلام) — https://sunnah.com/ibnmajah:3846"),
        DailyCard(id = "dua-sayyid-istighfar", title = "سيد الاستغفار", body = "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنتَ خَلَقْتَنِي وَأَنَا عَبْدُكَ وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ وَأَبُوءُ لَكَ بِذَنْبِي فَاغْفِرْ لِي فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنتَ", kind = "dua", palette = "nile", source = "صحيح البخاري 6306 — صحيح — https://sunnah.com/bukhari:6306"),
        DailyCard(id = "dua-adhab-jahannam", title = "دعاء الاستعاذة الكبرى", body = "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنْ عَذَابِ جَهَنَّمَ وَمِنْ عَذَابِ الْقَبْرِ وَمِنْ فِتْنَةِ الْمَحْيَا وَالْمَمَاتِ وَمِنْ شَرِّ فِتْنَةِ الْمَسِيحِ الدَّجَّالِ", kind = "dua", palette = "sand", source = "صحيح مسلم 588 — صحيح — https://sunnah.com/muslim:588"),
        DailyCard(id = "dua-subhan-bihamdihi", title = "تسبيح الصباح", body = "سُبْحَانَ اللهِ وَبِحَمْدِهِ", kind = "dua", palette = "sea", source = "صحيح مسلم 2691 — صحيح — https://sunnah.com/muslim:2691"),
        DailyCard(id = "quran-39-53", title = "لا تقنطوا", body = "قُلْ يَـٰعِبَادِىَ ٱلَّذِينَ أَسْرَفُوا۟ عَلَىٰٓ أَنفُسِهِمْ لَا تَقْنَطُوا۟ مِن رَّحْمَةِ ٱللَّهِ ۚ إِنَّ ٱللَّهَ يَغْفِرُ ٱلذُّنُوبَ جَمِيعًا ۚ إِنَّهُۥ هُوَ ٱلْغَفُورُ ٱلرَّحِيمُ", kind = "devotional", palette = "night", source = "https://quran.com/39/53"),
        DailyCard(id = "advice-start-day-dhikr", title = "ابدأ يومك بذكر", body = "ابدأ يومك بذكر الله قبل ما تفتح موبايلك؛ أول دقايق اليوم بترسم مزاج باقي اليوم.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-start-day-dhikr"),
        DailyCard(id = "advice-sleep-early", title = "نام بدري تصحى مرتاح", body = "النوم بدري مش رفاهية؛ هو اللي بيخليك تصحى لصلاة الفجر مرتاح وتكمل يومك بتركيز.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-sleep-early"),
        DailyCard(id = "advice-water-morning", title = "اشرب ميه أول ما تصحى", body = "كوباية ميه أول ما تصحى بتنشّط جسمك بعد ساعات النوم؛ خلّيها عادة قبل القهوة.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-water-morning"),
        DailyCard(id = "advice-walk-daily", title = "امشي كل يوم شوية", body = "مشي نص ساعة في اليوم بيفرق في صحتك ومزاجك؛ مش لازم جيم، خطواتك في مشاويرك كفاية.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-walk-daily"),
        DailyCard(id = "advice-eat-slowly", title = "كل على مهلك", body = "الأكل بسرعة بيتعب المعدة وبيخليك تاكل أكتر من احتياجك؛ خد وقتك وامضغ على مهلك.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-eat-slowly"),
        DailyCard(id = "quran-47-7", title = "انصر الله", body = "يَـٰٓأَيُّهَا ٱلَّذِينَ ءَامَنُوٓا۟ إِن تَنصُرُوا۟ ٱللَّهَ يَنصُرْكُمْ وَيُثَبِّتْ أَقْدَامَكُمْ", kind = "devotional", palette = "sand", source = "https://quran.com/47/7"),
        DailyCard(id = "advice-forgive-night", title = "سامح قبل ما تنام", body = "متدخلش تنام وقلبك شايل من حد؛ سامح عشان تنام مرتاح، والتسامح أولًا بيحرّرك انت.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-forgive-night"),
        DailyCard(id = "advice-call-parents", title = "اتصل بأهلك النهارده", body = "مكالمة دقيقتين لأمك أو أبوك بتفرق معاهم أكتر مما تتخيل؛ متستناش المناسبات عشان تسأل عليهم.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-call-parents"),
        DailyCard(id = "advice-kind-words", title = "خلّي لسانك حلو", body = "الكلمة الحلوة صدقة ومبتكلفش حاجة؛ جرّب تقول لحد النهارده كلمة طيبة من قلبك.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-kind-words"),
        DailyCard(id = "advice-save-first", title = "وفّر من مصروفك", body = "وفّر جزء صغير من أي فلوس بتدخلك قبل ما تصرفها؛ المبلغ الصغير المتكرر بيعمل فرق كبير مع الوقت.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-save-first"),
        DailyCard(id = "advice-review-bills", title = "راجع فواتيرك أول الشهر", body = "أول كل شهر راجع فواتيرك ومصاريفك الثابتة؛ اللي متعرفش رايح فين مش هتعرف توفره.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-review-bills"),
        DailyCard(id = "quran-62-10", title = "ابتغ من فضل الله", body = "فَإِذَا قُضِيَتِ ٱلصَّلَوٰةُ فَٱنتَشِرُوا۟ فِى ٱلْأَرْضِ وَٱبْتَغُوا۟ مِن فَضْلِ ٱللَّهِ وَٱذْكُرُوا۟ ٱللَّهَ كَثِيرًا لَّعَلَّكُمْ تُفْلِحُونَ", kind = "devotional", palette = "night", source = "https://quran.com/62/10"),
        DailyCard(id = "advice-kids-example", title = "علّم أولادك بالقدوة", body = "أولادك بيقلدوا اللي بيشوفوه مش اللي بيسمعوه؛ عايزهم يصلّوا، صلّي قدامهم.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-kids-example"),
        DailyCard(id = "advice-page-a-day", title = "اقرأ صفحة كل يوم", body = "صفحة واحدة من القرآن كل يوم أحسن من جزء مرة في الشهر وتقف؛ الاستمرارية هي اللي بتبني العادة.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-page-a-day"),
        DailyCard(id = "advice-dont-delay", title = "متأجلش اللي تقدر تخلصه", body = "المهمة اللي بتاخد خمس دقايق خلّصها دلوقتي؛ التأجيل بيحوّل الصغير لكبير.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-dont-delay"),
        DailyCard(id = "advice-count-blessings", title = "اشكر النعم اللي عندك", body = "قبل ما تنام عدّ تلات نعم عندك واشكر ربنا عليها؛ الشكر بيخليك تشوف الخير اللي متعود عليه.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-count-blessings"),
        DailyCard(id = "advice-listen-more", title = "اسمع أكتر ما تتكلم", body = "في أي خناقة اسمع للآخر قبل ما ترد؛ أغلب المشاكل بتكبر عشان كل واحد مستعجل يرد مش يفهم.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-listen-more"),
        DailyCard(id = "quran-90-4", title = "كبد", body = "لَقَدْ خَلَقْنَا ٱلْإِنسَـٰنَ فِى كَبَدٍ", kind = "devotional", palette = "sand", source = "https://quran.com/90/4"),
        DailyCard(id = "advice-apologize", title = "اعتذر لما تغلط", body = "الاعتذار مش ضعف؛ كلمة «أنا غلطان» بتقفل مشاكل كتير وبتكبّرك في عين اللي قدامك.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-apologize"),
        DailyCard(id = "advice-back-care", title = "خد بالك من ضهرك", body = "لو شغلك قاعد على مكتب، قوم اتحرك كل ساعة؛ ضهرك هيشكرك بعد عشر سنين.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-back-care"),
        DailyCard(id = "advice-shop-list", title = "متشتريش وانت جعان", body = "التسوق وانت جعان بيخليك تشتري حاجات مش محتاجها؛ كل قبل ما تنزل أو اكتب قايمة والتزم بيها.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-shop-list"),
        DailyCard(id = "advice-teach-ayah", title = "علّم ابنك آية", body = "علّم ابنك آية قصيرة كل أسبوع؛ اللي بيتعلمه صغير بيفضل معاه طول عمره.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-teach-ayah"),
        DailyCard(id = "advice-prayer-time", title = "صلّي في وقتها", body = "الصلاة في وقتها بتظبط يومك كله؛ خلّي مواعيدك تدور حوالين الصلاة مش العكس.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-prayer-time"),
        DailyCard(id = "quran-99-8", title = "مثقال ذرة شر", body = "وَمَن يَعْمَلْ مِثْقَالَ ذَرَّةٍ شَرًّا يَرَهُۥ", kind = "devotional", palette = "night", source = "https://quran.com/99/8"),
        DailyCard(id = "advice-emergency-number", title = "احفظ رقم الطوارئ", body = "احفظ رقم الإسعاف والطوارئ على موبايلك وعلّمه لأولادك؛ المعلومة دي ممكن تنقذ حياة في دقيقة.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-emergency-number"),
        DailyCard(id = "advice-verify-news", title = "متصدقش كل اللي بيتقال", body = "أي خبر يوصلك على واتساب راجعه من مصدر رسمي قبل ما تصدقه أو تبعته لغيرك.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-verify-news"),
        DailyCard(id = "advice-pray-for-others", title = "ادعي لأخواتك بظهر الغيب", body = "ادعي لحد بتحبه من غير ما يعرف؛ الدعاء بظهر الغيب مستجاب وبيترد عليك بمثله.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-pray-for-others"),
        DailyCard(id = "advice-calm-home", title = "خلّي بيتك هادي", body = "البيت الهادي بيبدأ منك؛ اخفض صوتك وانت بتتكلم، وهتلاقي البيت كله هدى معاك.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-calm-home"),
        DailyCard(id = "advice-learn-monthly", title = "اتعلم حاجة جديدة", body = "اتعلم حاجة جديدة كل شهر ولو صغيرة؛ التعلم المستمر هو اللي بيخلي العقل صاحي.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-learn-monthly"),
        DailyCard(id = "quran-94-5", title = "مع العسر يسر", body = "فَإِنَّ مَعَ ٱلْعُسْرِ يُسْرًا", kind = "devotional", palette = "sand", source = "https://quran.com/94/5"),
        DailyCard(id = "advice-no-debt-luxury", title = "بلاش ديون للكماليات", body = "متستلفش عشان تشتري حاجة مش ضرورية؛ اللي بيستلف لحاجة مش لازمة بيفضل قلقان لحد ما يسددها.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-no-debt-luxury"),
        DailyCard(id = "advice-help-someone", title = "ساعد حد النهارده", body = "ساعد حد محتاج ولو بحاجة بسيطة؛ الخير اللي بتعمله بيرجعلك في وقت مش متوقعه.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-help-someone"),
        DailyCard(id = "advice-time-with-kids", title = "اقعد مع أولادك", body = "اقعد مع أولادك كل يوم ولو ربع ساعة من غير موبايل؛ الوقت ده هو اللي بيبني علاقتك بيهم.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-time-with-kids"),
        DailyCard(id = "advice-check-papers", title = "راجع أوراقك المهمة", body = "راجع أوراقك المهمة كل فترة وتأكد إنها سارية؛ ورقة منتهية في وقت الحاجة بتضيّع يوم كامل.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-check-papers"),
        DailyCard(id = "advice-drink-water", title = "اشرب ميه كفاية", body = "جسمك محتاج ميه طول اليوم مش بس لما تعطش؛ خلّي إزازة جنبك واشرب منها على فترات.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-drink-water"),
        DailyCard(id = "quran-55-60", title = "جزاء الإحسان", body = "هَلْ جَزَآءُ ٱلْإِحْسَٰنِ إِلَّا ٱلْإِحْسَٰنُ", kind = "devotional", palette = "night", source = "https://quran.com/55/60"),
        DailyCard(id = "advice-past-is-past", title = "متزعلش على اللي فات", body = "اللي فات فات؛ اتعلم منه وكمل، والزعل على الماضي بيضيّع الحاضر من غير ما يغيّر حاجة.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-past-is-past"),
        DailyCard(id = "advice-say-hamd", title = "قول الحمد لله", body = "قول الحمد لله على كل حال؛ الرضا مش معناه الاستسلام، معناه إن قلبك مطمئن وهو بيشتغل.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-say-hamd"),
        DailyCard(id = "advice-work-home-balance", title = "وفّق بين شغلك وبيتك", body = "شغلك مهم بس بيتك أهم؛ حدّد وقت تقفل فيه الشغل وتفتح فيه البيت.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-work-home-balance"),
        DailyCard(id = "advice-anger-pause", title = "امسك لسانك وقت الغضب", body = "وقت الغضب الكلمة بتطلع من غير حساب؛ اسكت دقيقة وفكر، واللي هتقوله بعدها هيبقى أحسن.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-anger-pause"),
        DailyCard(id = "advice-start-important", title = "ابدأ بالأهم", body = "كل يوم ابدأ بأهم حاجة مش بأسهل حاجة؛ الإنجاز الصبح بيديك طاقة لباقي اليوم.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-start-important"),
        DailyCard(id = "quran-51-56", title = "الغاية من الخلق", body = "وَمَا خَلَقْتُ ٱلْجِنَّ وَٱلْإِنسَ إِلَّا لِيَعْبُدُونِ", kind = "devotional", palette = "sand", source = "https://quran.com/51/56"),
        DailyCard(id = "advice-kinship", title = "حافظ على صلة الرحم", body = "زور قرايبك أو اتصل بيهم بانتظام؛ صلة الرحم بتقوّي العيلة وبتجيب البركة.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-kinship"),
        DailyCard(id = "advice-care-for-self", title = "متنساش نفسك", body = "خد وقت لنفسك كل يوم ولو عشر دقايق؛ اللي مش بياخد باله من نفسه مش هيعرف ياخد باله من غيره.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-care-for-self"),
        DailyCard(id = "advice-write-tasks", title = "اكتب اللي عليك", body = "اكتب مهامك على ورقة أو على موبايلك؛ اللي مكتوب مبيتنسيش، واللي في دماغك بيتوه.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-write-tasks"),
        DailyCard(id = "advice-respect-all", title = "احترم الكبير والصغير", body = "الاحترام مش بالسن؛ احترم اللي قدامك أيًا كان، وهتلاقي الاحترام راجعلك.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-respect-all"),
        DailyCard(id = "advice-dua-always", title = "متبخلش بالدعاء", body = "ادعي ربنا في كل حاجة صغيرة وكبيرة؛ الدعاء عبادة، وربنا بيحب اللي بيسأله.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-dua-always"),
        DailyCard(id = "quran-21-107", title = "رحمة للعالمين", body = "وَمَآ أَرْسَلْنَٰكَ إِلَّا رَحْمَةً لِّلْعَٰلَمِينَ", kind = "devotional", palette = "night", source = "https://quran.com/21/107"),
        DailyCard(id = "advice-plan-day", title = "نظّم وقتك", body = "اعمل لنفسك جدول بسيط لليوم؛ الوقت اللي مش متخططله بيضيع من غير ما تحس.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-plan-day"),
        DailyCard(id = "advice-home-food", title = "كل من أكل البيت", body = "أكل البيت أوفر وأنضف وأصح؛ جرّب تقلل الأكل من بره وهتحس بالفرق في صحتك وفلوسك.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-home-food"),
        DailyCard(id = "advice-intention", title = "خلّي نيتك لله", body = "قبل أي شغل أو مشوار انوِ بيه وجه الله؛ النية بتحوّل العادة لعبادة.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-intention"),
        DailyCard(id = "advice-secret-good", title = "اعمل خير في السر", body = "اعمل خير من غير ما حد يعرف؛ الخير في السر أصدق وأقرب للقبول.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-secret-good"),
        DailyCard(id = "advice-learn-mistake", title = "اتعلم من غلطك", body = "الغلط مش نهاية العالم؛ افهم غلطك ومتكرروش، وده هو التعلم الحقيقي.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-learn-mistake"),
        DailyCard(id = "quran-33-41", title = "ذكر كثير", body = "يَٰٓأَيُّهَا ٱلَّذِينَ ءَامَنُوا۟ ٱذْكُرُوا۟ ٱللَّهَ ذِكْرًا كَثِيرًا", kind = "devotional", palette = "sand", source = "https://quran.com/33/41"),
        DailyCard(id = "advice-keep-wudu", title = "حافظ على وضوئك", body = "خلّي وضوءك حاضر طول ما تقدر؛ الوضوء طهارة وبيخلي الصلاة أقرب.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-keep-wudu"),
        DailyCard(id = "advice-weekly-spending", title = "راجع مصاريفك الأسبوعية", body = "كل أسبوع راجع مصاريفك وشوف راحت فين؛ المراجعة الأسبوعية أسهل من صدمة آخر الشهر.", kind = "advice", palette = "night", source = "https://rafeeq-eg.pages.dev/?card=advice-weekly-spending"),
        DailyCard(id = "advice-emergency-savings", title = "ادخر للطوارئ", body = "خلّي مبلغ صغير على جنب للطوارئ؛ اللي عنده احتياطي بينام مرتاح.", kind = "advice", palette = "nile", source = "https://rafeeq-eg.pages.dev/?card=advice-emergency-savings"),
        DailyCard(id = "advice-smile", title = "ابتسم في وش الناس", body = "الابتسامة صدقة وبتفتح قلوب؛ ابتسم وانت بتتعامل مع الناس وهتلاقي التعامل أسهل.", kind = "advice", palette = "sand", source = "https://rafeeq-eg.pages.dev/?card=advice-smile"),
        DailyCard(id = "advice-end-day-dua", title = "اختم يومك بدعاء", body = "قبل ما تنام ادعي ربنا واستغفر؛ اللي بينام على ذكر بيصحى على خير.", kind = "advice", palette = "sea", source = "https://rafeeq-eg.pages.dev/?card=advice-end-day-dua"),
        DailyCard(id = "quran-2-45", title = "الصبر والصلاة", body = "وَٱسْتَعِينُوا۟ بِٱلصَّبْرِ وَٱلصَّلَوٰةِ ۚ وَإِنَّهَا لَكَبِيرَةٌ إِلَّا عَلَى ٱلْخَٰشِعِينَ", kind = "devotional", palette = "night", source = "https://quran.com/2/45"),
        DailyCard(id = "quran-16-128", title = "مع المتقين", body = "إِنَّ ٱللَّهَ مَعَ ٱلَّذِينَ ٱتَّقَوا۟ وَّٱلَّذِينَ هُم مُّحْسِنُونَ", kind = "devotional", palette = "nile", source = "https://quran.com/16/128"),
        DailyCard(id = "quran-49-10", title = "إخوة", body = "إِنَّمَا ٱلْمُؤْمِنُونَ إِخْوَةٌ فَأَصْلِحُوا۟ بَيْنَ أَخَوَيْكُمْ ۚ وَٱتَّقُوا۟ ٱللَّهَ لَعَلَّكُمْ تُرْحَمُونَ", kind = "devotional", palette = "sand", source = "https://quran.com/49/10"),
        DailyCard(id = "quran-40-60", title = "ادعوني أستجب لكم", body = "وَقَالَ رَبُّكُمُ ٱدْعُونِىٓ أَسْتَجِبْ لَكُمْ ۚ إِنَّ ٱلَّذِينَ يَسْتَكْبِرُونَ عَنْ عِبَادَتِى سَيَدْخُلُونَ جَهَنَّمَ دَاخِرِينَ", kind = "devotional", palette = "sea", source = "https://quran.com/40/60"),
        DailyCard(id = "quran-87-14", title = "الفلاح", body = "قَدْ أَفْلَحَ مَن تَزَكَّىٰ", kind = "devotional", palette = "night", source = "https://quran.com/87/14"),
        DailyCard(id = "quran-92-5", title = "العطاء والتقوى", body = "فَأَمَّا مَنْ أَعْطَىٰ وَٱتَّقَىٰ", kind = "devotional", palette = "nile", source = "https://quran.com/92/5"),
        DailyCard(id = "quran-5-35", title = "الوسيلة", body = "يَٰٓأَيُّهَا ٱلَّذِينَ ءَامَنُوا۟ ٱتَّقُوا۟ ٱللَّهَ وَٱبْتَغُوٓا۟ إِلَيْهِ ٱلْوَسِيلَةَ وَجَٰهِدُوا۟ فِى سَبِيلِهِۦ لَعَلَّكُمْ تُفْلِحُونَ", kind = "devotional", palette = "sand", source = "https://quran.com/5/35"),
    )

    /** Days since the epoch, UTC — the same ordinal the React rotation uses. */
    fun ordinal(day: String): Long = try { LocalDate.parse(day).toEpochDay() } catch (e: DateTimeParseException) { Long.MIN_VALUE }

    private fun cardFamily(card: DailyCard): String = card.id.substringBefore("-").ifEmpty { card.source }

    /** The rotation pool: at most [SOURCE_CAP] cards per source, families interleaved. */
    fun rotationPool(deck: List<DailyCard> = DECK, cap: Int = SOURCE_CAP): List<DailyCard> {
        val used = LinkedHashMap<String, Int>()
        val out = mutableListOf<DailyCard>()
        for (card in deck) {
            val key = card.source.ifEmpty { card.id }
            val seen = used.getOrDefault(key, 0)
            if (seen >= cap) continue
            used[key] = seen + 1
            out.add(card)
        }
        return interleaveFamilies(out)
    }

    fun interleaveFamilies(cards: List<DailyCard>): List<DailyCard> {
        val groups = LinkedHashMap<String, MutableList<DailyCard>>()
        for (card in cards) groups.getOrPut(cardFamily(card)) { mutableListOf() }.add(card)
        val families = groups.entries.sortedWith(compareByDescending<Map.Entry<String, List<DailyCard>>> { it.value.size }.thenBy { it.key })
        fun spread(remaining: List<Map.Entry<String, List<DailyCard>>>): List<DailyCard> {
            if (remaining.size <= 1) return if (remaining.isEmpty()) emptyList() else remaining[0].value.toList()
            val largest = remaining[0]
            val rest = spread(remaining.drop(1))
            val gaps = rest.size + 1
            val out = mutableListOf<DailyCard>()
            var used = 0
            for (gap in 0 until gaps) {
                val target = Math.round((gap + 1).toDouble() * largest.value.size / gaps).toInt()
                while (used < target) out.add(largest.value[used++])
                if (gap < rest.size) out.add(rest[gap])
            }
            return out
        }
        return spread(families)
    }

    private fun isDevotional(card: DailyCard) = card.kind == "devotional"
    fun isDevotionalDay(day: String): Boolean {
        val index = ordinal(day)
        if (index == Long.MIN_VALUE) return false
        return ((index % DEVOTIONAL_EVERY) + DEVOTIONAL_EVERY) % DEVOTIONAL_EVERY == DEVOTIONAL_EVERY - 1L
    }

    /**
     * The card for a yyyy-MM-dd day. Never null for a valid day: the deck itself is the fallback.
     *
     * [deck] lets a published bank stand in for the bundled 114 (main, 29 Dec 2026) while the same
     * rotation rules run over it: an ayah every fifth day, the rest from the information side. The
     * rhythm is unchanged; only the pool is bigger, so the card a person sees is new for as long as
     * the bank lasts instead of repeating every 114 days.
     */
    fun cardForDay(
        day: String,
        personal: List<DailyCard> = emptyList(),
        deck: List<DailyCard> = DECK,
    ): DailyCard? {
        val pool = rotationPool(deck)
        return pickRotationCard(day, pool, personal) ?: dayCardFallback(day)
    }

    fun pickRotationCard(day: String, pool: List<DailyCard>, personal: List<DailyCard> = emptyList()): DailyCard? {
        val index = ordinal(day)
        if (index == Long.MIN_VALUE) return null
        val list = pool.filterNotNull()
        val devotional = list.filter(::isDevotional)
        val information = list.filter { !isDevotional(it) }
        val mine = personal.filterNotNull()
        val devotionalIndex = Math.floorDiv(index, DEVOTIONAL_EVERY.toLong())
        val informationIndex = index - Math.floorDiv(index + 1, DEVOTIONAL_EVERY.toLong())
        if (isDevotionalDay(day) && devotional.isNotEmpty()) {
            return devotional[Math.floorMod(devotionalIndex, devotional.size.toLong()).toInt()]
        }
        if (mine.isNotEmpty() && Math.floorMod(informationIndex, PERSONAL_EVERY.toLong()) == PERSONAL_EVERY - 1L) {
            return mine[Math.floorMod(Math.floorDiv(informationIndex, PERSONAL_EVERY.toLong()), mine.size.toLong()).toInt()]
        }
        if (information.isNotEmpty()) {
            val deckIndex = informationIndex - (if (mine.isNotEmpty()) Math.floorDiv(informationIndex + 1, PERSONAL_EVERY.toLong()) else 0)
            return information[(((deckIndex % information.size) + information.size) % information.size).toInt()]
        }
        if (mine.isNotEmpty()) return mine[Math.floorMod(informationIndex, mine.size.toLong()).toInt()]
        return if (devotional.isNotEmpty()) {
            devotional[Math.floorMod(devotionalIndex, devotional.size.toLong()).toInt()]
        } else null
    }

    private fun dayCardFallback(day: String): DailyCard? {
        if (DECK.isEmpty()) return null
        val index = ordinal(day)
        if (index == Long.MIN_VALUE) return null
        return DECK[Math.floorMod(index, DECK.size.toLong()).toInt()]
    }
}
