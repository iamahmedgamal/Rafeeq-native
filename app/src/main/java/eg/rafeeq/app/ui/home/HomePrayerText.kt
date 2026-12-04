package eg.rafeeq.app.ui.home

/** HomeHub.jsx:172-175 prayerPlace and :188-190 hijriToday, as pure functions. */
object HomePrayerText {
    fun place(locationIsGps: Boolean, weatherIsGps: Boolean, weatherCoordMatches: Boolean, weatherCity: String?, gov: String?, city: String?): String =
        if (locationIsGps) {
            if (weatherIsGps && weatherCoordMatches && weatherCity != "موقعك الحالي" && !weatherCity.isNullOrEmpty()) weatherCity
            else if (!gov.isNullOrEmpty() && !Regex("GPS|موقعك الحالي").containsMatchIn(gov)) gov
            else "حسب موقع الجهاز"
        } else eg.rafeeq.app.worship.PrayerCities.label(if (!city.isNullOrEmpty()) city else gov)

    /** Cache date wins when it is today's; the device Umm al-Qura date otherwise. */
    fun hijri(cacheDateKey: String?, cacheHijri: String?, todayKey: String, device: String): String =
        if (cacheDateKey == todayKey && !cacheHijri.isNullOrEmpty()) DateText.hijriApiToWords(cacheHijri) else device
}
