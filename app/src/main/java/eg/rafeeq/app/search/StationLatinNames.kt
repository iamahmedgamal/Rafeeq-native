package eg.rafeeq.app.search

/**
 * Documented Latin names for the transit proper names the app ships:
 * every Cairo Metro station (99), every LRT / East and West Nile
 * Monorail / BRT station (74 unique names), and the core places named
 * inside the 77 microbus hub titles plus Ismailia, Suez and Marsa
 * Matrouh (84 places, Alexandria from the app dictionary). Researched 2026-12-18 from sources actually
 * opened: Cairo Governorate English transport pages, Mobility Cairo
 * (RATP Dev, Line 3 operator), NAT Line 4 lists, Cairo Metro, and
 * corroborating English references where no official list exists.
 * Each entry is the primary sourced spelling; documented alternate
 * spellings follow it as extra search keywords. Ten small places
 * (e.g. سبرباي، ترعة مشتول، أبو حاكم) had no sourced Latin spelling
 * and stay Arabic-only rather than carrying an invented name.
 * Full per-name source URLs are kept with the research files that
 * produced this table; do not hand-edit a spelling without a source.
 */
object StationLatinNames {
    /** Arabic proper name -> Latin search keywords (primary name first). */
    val MAP: Map<String, String> = mapOf(
        "طريق الإسكندرية الصحراوي" to "Alexandria Road Cairo-Alexandria Desert Road",
        "العقيد أحمد عبد الرحيم" to "Colonel Ahmed Abdel Rahim Colonel Ahmed Abdel-Rahim",
        "جامعة الأهرام الكندية" to "Ahram Canadian University",
        "مدينة الفنون والثقافة" to "Arts and Culture City Arts & Culture City City of Arts and Culture",
        "الفريق إبراهيم عرابي" to "Lieutenant General Ibrahim Orabi Field Marshal Ibrahim Orabi",
        "القيادة الاستراتيجية" to "Strategic Command Center Octagon Strategic Command The Octagon",
        "المتحف المصري الكبير" to "Grand Egyptian Museum The Grand Egyptian Museum",
        "المشير أحمد إسماعيل" to "Field Marshal Ahmed Ismail Marshal Ahmed Ismail",
        "جامعة الدول العربية" to "Gamet El Dowel Gamat El Dowal League of Arab States",
        "الإسكندرية" to "Alexandria", // spelling from the app's own dictionary
        "الإسكندرية الزراعي" to "Alexandria Agricultural Road Alexandria Agricultural",
        "مسجد الفتاح العليم" to "Al-Fattah Al-Aleem Mosque",
        "القلج / محمد نجيب" to "El Qalag Al-Qalaj Mohamed Naguib",
        "حي المال والأعمال" to "Financial District CBD Central Business District",
        "طريق العين السخنة" to "Ain Sokhna Road",
        "كاتدرائية الميلاد" to "Cathedral of the Nativity Cathedral of the Nativity of Christ Nativity Cathedral",
        "العاصمة الإدارية" to "New Administrative Capital",
        "المنطقة الصناعية" to "Industrial Zone Industrial Park",
        "مدينة الشيخ زايد" to "Sheikh Zayed City",
        "أكاديمية الشرطة" to "Police Academy",
        "العاشر من رمضان" to "10th of Ramadan 10th of Ramadan City",
        "القومية العربية" to "El Qawmeya El Arabia El-Qawmia",
        "جمال عبد الناصر" to "Gamal Abdel Nasser Nasser",
        "عبد المنعم رياض" to "Abdel Moneim Riad",
        "نقابة المهندسين" to "Engineers Syndicate Engineers Association Engineers Syndicate Club",
        "أكتوبر الجديدة" to "New October",
        "الطريق الدائري" to "Ring Road",
        "المستشفى الجوي" to "Air Force Hospital",
        "جامعة 6 أكتوبر" to "6th of October University",
        "محور روض الفرج" to "Rod El Farag Axis Rod El Farag Rod al-Farag Corridor",
        "نزلة عبد اللاه" to "Nazlat `Abd Allah Nazlat ‘Abd Allāh Nazlet `Abdalla",
        "استاد القاهرة" to "Cairo Stadium Stadium",
        "التجمع الخامس" to "Fifth Settlement 5th Settlement",
        "المرج الجديدة" to "New El Marg Al-Marj Al-gadida El Marg New El-Marg",
        "المشير طنطاوي" to "Field Marshal Tantawy El-Moshir Tantawy Field Marshal Tantawi Marshal Tantawi",
        "بولاق الدكرور" to "Boulak El Dakrour Bolak El Dakrour",
        "ثكنات المعادي" to "Sakanat El-Maadi Maadi Barracks",
        "جامعة القاهرة" to "Cairo University",
        "جيهان السادات" to "Jihan El-Sadat Jehan Sadat",
        "حدائق الأشجار" to "Hadayek El Ashgar Al-Ashjar Gardens Hadaeq El Ashgar Hadayeq Al-Ashgar",
        "حدائق الأهرام" to "Al-Ahram Gardens Ahram Gardens Hadayek El Ahram",
        "حدائق الزيتون" to "Hadayek El Zeitoun Hadayek ElZaytoun Hadayeq El-Zaitoun",
        "حدائق العاصمة" to "Capital Gardens Badr El Gedida Hadayek al-Assema Hadayek al-Assima New Badr",
        "حدائق المعادي" to "Hadayek El Maadi Hadayek El-Maadi",
        "حلمية الزيتون" to "Helmiet El Zeitoun Helmeyat Al-Zaytoun Helmeyet El-Zaitoun",
        "زهراء المعادي" to "Zahraa Al-Maadi Zahraa El Maadi",
        "عمر بن الخطاب" to "Omar Ibn El Khattab Omar Ibn El-Khattab",
        "مدينة العدالة" to "Justice City",
        "مدينة المعرفة" to "Knowledge City",
        "ميدان الرماية" to "El Remaya Al-Rimaya El Remaya Square Remaya Square Shooting Square",
        "نيو هليوبوليس" to "New Heliopolis",
        "البحر الأعظم" to "El-Bahr El-Azam El Bahr El Aazam",
        "الحي الحكومي" to "Government District",
        "السيدة عائشة" to "Sayyida Aisha Sayeda Aisha",
        "الملك الصالح" to "El Malek El Saleh Al-Malik Al-Salih El-Malek El-Saleh King Saleh",
        "جامعة الأزهر" to "Al-Azhar University Al Azhar University",
        "حمامات القبة" to "Hammamat El Qobba Hammamat El-Qobba",
        "كلية الزراعة" to "Kolleyyet El-Zeraa Faculty of Agriculture Koliet el zeraa",
        "مؤسسة الزكاة" to "Zakat Foundation",
        "مدينة العبور" to "Obour City El Obour Obour",
        "مطار العاصمة" to "Capital Airport",
        "ميدان الجيزة" to "Giza Square",
        "أرض المعارض" to "Fair Zone Ard El Maared",
        "أم المصريين" to "Om El Masryeen Giza Suburbs Omm El-Masryeen",
        "الأوتوستراد" to "Autostrad",
        "الإسماعيلية" to "Ismailia",
        "الحي السابع" to "Seventh District 7th District",
        "الحي العاشر" to "10th District",
        "السيدة زينب" to "Sayeda Zeinab Al-Sayeda Zeinab Alsayeda Zainab",
        "باب الشعرية" to "Bab El Shaariya Bab El Shaaria",
        "جامعة حلوان" to "Helwan University Capital University",
        "جولدن سكوير" to "Golden Square",
        "حدائق حلوان" to "Hadayek Helwan",
        "شبرا - بنها" to "Shubra Banha Shubra-Benha Shubra/Benha",
        "شبرا الخيمة" to "Shubra El Kheima Shubra Al Kheima Shubra El-Kheima",
        "طرة الأسمنت" to "Tora El Asmant Tora El-Asmant",
        "طريق السويس" to "Suez Road",
        "كلية البنات" to "Kolleyet El Banat Girls' College Koleyet El-Banat",
        "كوبري القبة" to "Kobri El Qobba Kobri El-Qobba kobry Al-Qubba",
        "منشية الصدر" to "Manshiet El Sadr Manshiet El-Sadr",
        "أحمد عرابي" to "Ahmed Orabi Orabi",
        "الشيخ زايد" to "Sheikh Zayed Sheikh Zayed City",
        "المستثمرين" to "Al-Mostasmerin Investors North Investors South Investors",
        "دار السلام" to "Dar El Salam Dar El-Salam",
        "سانت تريزا" to "Saint Teresa St. Teresa",
        "سراي القبة" to "Saray El Qobba Saray Al-Qubba Saray El-Qobba",
        "شبين الكوم" to "Shibin El Kom",
        "صفاء حجازي" to "Safaa Hegazy",
        "صن كابيتال" to "Sun Capital",
        "عدلي منصور" to "Adly Mansour",
        "عزبة النخل" to "Ezbet El Nakhl Ezbet El-Nakhl",
        "مرسى مطروح" to "Marsa Matrouh Mersa Matrouh",
        "نادي الشمس" to "El Shams Club Nadi El-Shams",
        "هشام بركات" to "Hesham Barakat Hisham Barakat",
        "وادي النيل" to "Wadi El Nile",
        "وان ناينتي" to "One Ninety",
        "وراق الحضر" to "Waraq al-Hadar",
        "أحمد حلمي" to "Ahmed Helmy",
        "الأهرامات" to "Pyramids El Ahram",
        "التوفيقية" to "Tawfikia",
        "العمرانية" to "Omraniya",
        "الكيت كات" to "Kit-Kat Kit Kat",
        "المريوطية" to "Mariouteya El Marrioutiya Marioutiya Maryoteya",
        "المنصورية" to "Mansouria Mansouriya",
        "المهندسين" to "Mohandessin El Mohandeseen",
        "الهايكستب" to "El Haykestep",
        "بيت الوطن" to "Beit Al-Watan Biet El-Watan",
        "روض الفرج" to "Rod El Farag Rowd al-Farag",
        "ساقية مكي" to "Sakiat Mekki Sakiat Mekky",
        "سعد زغلول" to "Saad Zaghloul",
        "طرة البلد" to "Tora El Balad Tora El-Balad",
        "عبده باشا" to "Abdou Pasha Abdo Pasha",
        "عين حلوان" to "Ain Helwan",
        "كفر الشيخ" to "Kafr El-Sheikh Kafr El Sheikh",
        "محمد نجيب" to "Mohamed Naguib",
        "مدينة بدر" to "Badr City Badr",
        "مدينة نصر" to "Nasr City",
        "مكرم عبيد" to "Makram Ebeid",
        "هليوبوليس" to "Heliopolis Heliopolis Square",
        "6 أكتوبر" to "6th of October 6th of October City",
        "أبو حماد" to "Abu Hammad",
        "ألف مسكن" to "Alf Maskan",
        "الأربعين" to "El Arbaeen",
        "الإمامين" to "Al-Imamayn",
        "الحسينية" to "El Husseiniya",
        "الخلفاوي" to "Khalafawy",
        "الدمرداش" to "El Demerdash El-Demerdash",
        "الروبيكي" to "El Robbiki El-Robaiky",
        "الزقازيق" to "Zagazig",
        "الطالبية" to "El Talbiya Talbeya Talbiya",
        "العباسية" to "El Abassiya Abbasia Abbassia Abbassiya",
        "المستقبل" to "Mostakbal Future",
        "المنصورة" to "Mansoura",
        "النوافعة" to "An Nawafi`ah An Nawāfi‘ah",
        "بني سويف" to "Beni Suef",
        "رأس البر" to "Ras el-Barr",
        "صقر قريش" to "Saqr Quraish",
        "مار جرجس" to "Mar Girgis",
        "مسجد مصر" to "Misr Mosque",
        "وادي حوف" to "Wadi Hof",
        "ابوكبير" to "Abu Kebir",
        "الأهرام" to "El Ahram Al-Ahram",
        "الأوبرا" to "Opera",
        "الاستاد" to "Stadium",
        "البحيرة" to "Beheira El Beheira",
        "التحرير" to "Tahrir",
        "الجزائر" to "Algeria",
        "الحي R1" to "R1 Residential District R1",
        "الحي R2" to "R2 Residential District R2",
        "الزهراء" to "El Zahraa El-Zahraa' Zahraa",
        "السادات" to "Sadat Tahrir",
        "السبتية" to "El Sabtiya",
        "السودان" to "Sudan",
        "الشهداء" to "Al Shohadaa Al-Shohadaa Al-Shuhada Ramses",
        "الفسطاط" to "Fustat Al-Fustat El Fustat Fostate",
        "القاهرة" to "Cairo",
        "المؤسسة" to "Moassasa",
        "المساحة" to "El Mesaha Al-Masaah Al-Masaha El Mesaha Square",
        "المطبعة" to "El Matbaa Al-Matba'a",
        "المطرية" to "El Matareya Al-Matareya El-Matareyya",
        "المظلات" to "El Mazallat Mezallat",
        "المعادي" to "Maadi El-Maadi",
        "المعصرة" to "El Maasara El-Maasara",
        "ام عجرم" to "Omm Egrim",
        "بورسعيد" to "Port Said",
        "عين شمس" to "Ain Shams",
        "كوتسيكا" to "Kotsika Kozzika",
        "ماسبيرو" to "Maspero",
        "مول مصر" to "Mall of Egypt",
        "إمبابة" to "Imbaba",
        "الأقصر" to "Luxor",
        "البحوث" to "El Bohouth El Bohoth",
        "البوهي" to "El-Bohy",
        "الجولف" to "Golf",
        "الجيزة" to "Giza",
        "الحصري" to "Al Hosary",
        "الخصوص" to "El Khasous Al-Khosoos",
        "الروضة" to "El Rawda Rawda",
        "الزهور" to "Al Zohur Al-Zuhur Az-Zuhūr",
        "السلام" to "El Salam Al-Salam",
        "السويس" to "Suez",
        "الشروق" to "El Shorouk El Shorouk City El-Shorouk",
        "العبور" to "Obour El Obour El-Obour",
        "العتبة" to "Ataba Attaba El-Ataba",
        "العريش" to "El Arish Al Areesh Arish",
        "الفيوم" to "Faiyum Fayoum",
        "اللوتس" to "Al-Lotus El Lotus Lotus",
        "المقطم" to "Mokattam",
        "المنيا" to "Minya",
        "المنيب" to "El Mounib El-Mounib",
        "النرجس" to "Al-Narges El Narges El-Nargus",
        "النزهة" to "El Nozha El-Nozha",
        "الوراق" to "El Warraq El Waraq",
        "دمنهور" to "Damanhur Damanhour",
        "شرويدة" to "Sharwaida",
        "مدينتي" to "Madinaty",
        "أسوان" to "Aswan",
        "أسيوط" to "Asyut Assiut",
        "الجيش" to "El Geish",
        "الدقي" to "Dokki",
        "المرج" to "El Marg Al-Marg El-Marg",
        "النصر" to "Nasr El Nasr",
        "الهرم" to "El Haram Haram",
        "بشتيل" to "Bashteel",
        "بهتيم" to "Bahtim Behtim",
        "حلوان" to "Helwan",
        "دمياط" to "Damietta",
        "رمسيس" to "Ramses",
        "سندوب" to "Sandoub",
        "سوهاج" to "Sohag",
        "فاقوس" to "Faqous Faqus",
        "لبنان" to "Lebanon Lebnan",
        "مدكور" to "Madkour Madkor",
        "مسطرد" to "Mostorod",
        "هارون" to "Haroun",
        "بنها" to "Banha Benha",
        "شبرا" to "Shubra",
        "طنطا" to "Tanta",
        "عبود" to "Abboud",
        "غمرة" to "Ghamra",
        "فيصل" to "Faisal",
        "قباء" to "Qubaa Qobaa",
        "مسرة" to "Massara Masarra",
        "مشعل" to "Mashal",
        "بدر" to "Badr",
        "شطا" to "Shata Sheikh Shata",
        "قنا" to "Qena",
    )

    // Longest first, so «زهراء المعادي» wins over «المعادي» and
    // «المرج الجديدة» over «المرج» inside a compound title.
    private val byLength: List<Map.Entry<String, String>> =
        MAP.entries.sortedByDescending { it.key.length }

    /**
     * Latin keywords for an exact proper name, or for every documented
     * proper name contained in a compound title («موقف رمسيس (أحمد حلمي
     * والسبتية)» -> Ramses + Ahmed Helmy + El Sabtiya). A contained name
     * must sit on a word boundary, so «بدر» never fires inside another
     * word. Empty when nothing documented matches.
     */
    fun keywordsFor(title: String): String {
        val text = title.trim()
        MAP[text]?.let { return it }
        val found = LinkedHashSet<String>()
        val claimed = BooleanArray(text.length)
        for ((arabic, latin) in byLength) {
            var from = 0
            while (true) {
                val at = text.indexOf(arabic, from)
                if (at < 0) break
                val end = at + arabic.length
                // A single attached clitic («والسبتية», «بكفر الشيخ»,
                // «بالإسكندرية») still counts as a word boundary.
                val beforeOk = at == 0 || !text[at - 1].isArabicLetter() ||
                    (text[at - 1] in "وبلفك" &&
                        (at == 1 || !text[at - 2].isArabicLetter()))
                val afterOk = end == text.length || !text[end].isArabicLetter()
                val free = (at until end).none { claimed[it] }
                if (beforeOk && afterOk && free) {
                    found += latin
                    for (i in at until end) claimed[i] = true
                    break
                }
                from = at + 1
            }
        }
        return found.joinToString(" ")
    }

    private fun Char.isArabicLetter(): Boolean = this in '\u0621'..'\u064A'

    /** Arabic names whose documented Latin spelling contains [latinWord]
     *  ("shubra" -> شبرا، شبرا الخيمة…), so a Latin query reaches Arabic
     *  titles that carry no Latin keywords of their own. */
    fun arabicForLatin(latinWord: String): List<String> {
        val w = latinWord.lowercase(java.util.Locale.ROOT).trim()
        if (w.length < 3) return emptyList()
        return MAP.entries.filter { (_, latin) ->
            latin.lowercase(java.util.Locale.ROOT).split(Regex("[^a-z0-9]+")).any { it == w || it.startsWith(w) }
        }.map { it.key }
    }

}
