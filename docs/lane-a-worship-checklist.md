# Lane A - Worship: per-screen checklist

Source of truth: legacy repo `iamahmedgamal/Rafeeq` at 2.10.53 (`src/components/Worship.jsx`, 1529 lines).
Line references below are to that file unless stated. A screen counts closed only when every row in
its table is matched, the string diff is 0, the logic it uses has a parity case, and light/dark renders
are checked. Anything marked DEVICE-ONLY cannot be verified without a phone and is never reported done.

Entry: `lanes/WorshipLane.kt` (tabId `worship`, Ask FAB hidden - legacy hides it on this tab).
Sub-tabs (Worship.jsx:1116-1117): المواقيت · المصحف · الأذكار · الاستماع · المسبحة.

## 1. المواقيت (prayers)

| # | Item | Legacy |
|---|------|--------|
| 1.1 | Next-prayer card: label «الصلاة الجاية: {label}», countdown `remainingAr(minsLeft)`, progress bar width = pct, bar colour amber when minsLeft <= 15 | 1240-1252 |
| 1.2 | City picker: option «حسب موقعي» (value "") + 27 governorates; picking a city writes `rafeeq_prayer_city_mode=manual` and `rafeeq_prayer_city`; picking "" writes `auto` | 1264-1270 |
| 1.3 | Governorate + timezone line: `{gov} · توقيت مصر` when tz is Africa/Cairo, else the tz name | 1272 |
| 1.4 | Method line: «المواقيت حسب طريقة …» from `prayerMethodLabel`; GPS mode falls back to «الحساب المعتمدة في منطقتك», manual to «الهيئة المصرية العامة للمساحة» | 1273 |
| 1.5 | Location denied card + «افتح الإعدادات وفعّل الموقع» (native) / «اسمح من إعدادات المتصفح» (web) + the lock-icon hint paragraph | 1274 |
| 1.6 | Location unavailable (not denied) line + «استخدم موقعي الحالي» action | 1275 |
| 1.7 | Notifications denied card + enable action + browser hint | 1276 |
| 1.8 | GPS enable error line (`role=alert`) and legacy-notification migration error text | 1277-1278 |
| 1.9 | Refresh error line: «المواقيت ما اتحدثتش.» + «جرّب تاني» | 1279 |
| 1.10 | Loading line «جاري تحديث المواقيت...» only while nothing is cached | 1280 |
| 1.11 | Hijri line «{hijri words} · {dd month yyyy}» from `hijriApiToWords` + Latin-digit Arabic date | 1282 |
| 1.12 | Five prayer tiles with `formatPrayerTime`, next one highlighted (border-brand + mint-wash) | 1284-1291 |
| 1.13 | «الصلاة في السفر» details block + dar-alifta link | 1294-1297 |
| 1.14 | «مصدر المواقيت» details block | 1298 |
| 1.15 | Fasting reminder card (title + detail) from `getFastingReminder` | 1299-1304 |
| 1.16 | Khatma planner: 15/30/60 picker, «{n} صفحة يومياً (حوالي {m} صفحات بعد كل صلاة)», progress «صفحة {p} من 604 ({pct}%)», today toggle «علّم إني خلّصت ورد النهاردة» / «✓ خلّصت ورد النهاردة», streak «{n} يوم/أيام ورا بعض», optional daily reminder time with «اضغط لتحديد الوقت» hint and «إلغاء» | 1300-1320 |
| 1.17 | Prayer log: «{done} / 5 فروض», five toggle tiles, month grid with `startWeekday` padding and per-day colours (5/5 brand, partial mint, none cream) | 1322-1345 |
| 1.18 | Storage keys: `rfq_prayer_log`, `rfq_khatmah_done` (trimmed to newest 400 keys), `rfq_khatmah_days`, `rfq_khatmah_remind`, `rafeeq_prayer_city`, `rafeeq_prayer_city_mode`, `rafeeq_prayer_times`, `rfq_prayer_calendar` | 145-191 |

States: loading (no cache), cached, error+retry, GPS denied, GPS unavailable, notifications denied,
empty log (month grid all cream). Offline: cached snapshot renders; refresh line appears.

## 2. المصحف (quran)

| # | Item | Legacy |
|---|------|--------|
| 2.1 | Offline banner «المصحف كامل، أوفلاين بعد أول تحميل» + «تحميل المصحف كاملاً», hidden once anything is cached or a download runs | 1121-1127 |
| 2.2 | Resume card: «استكمال القراءة والتدبر», `{surah} · صفحة {page}`, «{n} صفحة محفوظة أوفلاين» or «حمّل جزءاً للقراءة بدون إنترنت», buttons «التفسير الميسر», «إعدادات والتحميل»/«إخفاء الإعدادات», «كمّل من هنا» | 1128-1140 |
| 2.3 | Source line «المصدر: مصحف المدينة المنورة …» | 1141 |
| 2.4 | Tools row: reciter select (8), page jump 1-604 with «فتح» | 1142-1147 |
| 2.5 | Download block: juz select 1-30, «تحميل الجزء», «تحميل المصحف كاملاً», «إيقاف» while busy, cache clear icon, progress «تم تحميل {done} من {total} صفحة (تعذر {failed})» | 1149-1180 |
| 2.6 | Bookmarks row «علامات مرجعية:» + «صفحة {p}» chips | 1182-1189 |
| 2.7 | Quick jump: surah select («{n}. {name} ({ayahs} · ص {page})»), juz select, name search box «أو ابحث باسم السورة...», result grid | 1191-1215 |
| 2.8 | Reader dialog: page image/SVG, surah name, ayah overlay, tafsir edition picker, bookmark toggle, prev/next page, juz label | 396-410, 234 |
| 2.9 | Tafsir dialog: per-ayah tafsir, loading state, edition switch, error | 320-352 |
| 2.10 | Keys: `rafeeq_last_mushaf_page`, `rafeeq_last_mushaf_surah`, `rafeeq_mushaf_bookmarks`, `rafeeq_mushaf_mode`, `rafeeq_tafsir_ed`, `rafeeq_reciter`, `rafeeq_quran_play_mode` | 124-172 |

States: no cache, partial cache, downloading, download failed count, empty bookmarks (row hidden),
search with no match (empty grid), page load error (retry), offline page miss.

## 3. الأذكار (adhkar)

| # | Item | Legacy |
|---|------|--------|
| 3.1 | Search box «ابحث في الأذكار أو الاستخارة أو السفر...» | 1361-1364 |
| 3.2 | Category chips from ADHKAR_CATS + remote custom categories | 1366-1371 |
| 3.3 | Completed banner «تقبّل الله! أتممت جميع «{cat}» اليوم» + second line | 1374-1377 |
| 3.4 | Dhikr card: category, reference, text, remaining button «متبقي {n}» / «تم» when 0, «بطاقة الذكر (صورة)» share action, reset icon | 1379-1410 |
| 3.5 | Counts reset daily by Cairo date (`rfq_dhikr_counts.day`) | 198-199 |
| 3.6 | Remote-added adhkar (`remoteCfg.customAdhkar`) merge with «مضاف من إدارة رفيق» ref | 808-810 |

States: empty search result, completed category, zero-remaining card, share failure (silent).

## 4. الاستماع (radio + surah player)

| # | Item | Legacy |
|---|------|--------|
| 4.1 | Surah player card: reciter select, surah select, «السابقة»/«تشغيل»-«إيقاف»/«التالية», auto-advance on end, error «تعذر تشغيل التلاوة. تأكد من الإنترنت.» | 1442, 1446-1477 |
| 4.2 | Radio card: «إذاعة القرآن الكريم من القاهرة», play/pause, «تبديل السيرفر», loading «جاري التشغيل… قد ياخد لحظات · اضغط للإلغاء», error line | 1443-1461 |
| 4.3 | Radio URL lookup via mp3quran API with 4s timeout, then stream fallbacks; native path uses the MediaNotif plugin | 622-780 |
| 4.4 | Keys: `rafeeq_listen_reciter`, `rafeeq_listen_surah` | 1447-1448 |

DEVICE-ONLY: media notification / lock-screen controls, native audio focus, actual stream playback.

## 5. المسبحة (tasbih)

| # | Item | Legacy |
|---|------|--------|
| 5.1 | Target select 33/100/1000, reset icon | 1424-1426 |
| 5.2 | Big round counter with «اضغط للتسبيح», haptic on tap | 1428-1433 |
| 5.3 | «الهدف الحالي: {n} تسبيحة» | 1435 |
| 5.4 | Keys `rfq_tasbeeh_count`, `rfq_tasbeeh_target` | 200-201 |

## Cross-cutting

- RTL, Arabic-Indic digits forbidden (Latin digits everywhere), light/dark/320dp.
- Adhan scheduling and the notification sheet (quiet hours, tone) live in `utils/notificationPrefs.js`
  and `App.jsx`; confirm with the foundation whether the sheet is shell-owned. DEVICE-ONLY for delivery.
- Qibla is NOT shipped by design: `tests/radio_qibla_349.test.mjs` asserts no QiblaCard exists
  («no live compass proven on a device»). `calcQiblaAngle` is ported and tested but has no screen.

## Closed so far

Logic only (0 screens closed, no build box on this machine):
`PrayerCalendar`, `WorshipHelpers`, `MushafIndex`, `WorshipDateFormat`, `PrayerCities`, `Khatma`,
`WirdResumeReader` - 1511 parity cases green against the legacy JS (`native/parity/run-worship-parity.sh`).

## Screens written (not closed: no build box here, so nothing compiled or rendered yet)

- `worship/ui/WorshipScreen.kt` - sub-tab strip (5 tabs) + المواقيت (next-prayer card, city picker, governorate/timezone,
  method line, refresh states, hijri+date, five tiles, fasting card, khatma planner, prayer log, month grid),
  الأذكار (search, category chips, completed banner, dhikr cards with remaining counter), المسبحة (33/100/1000, big
  counter + haptic, «تصفير»).
- `worship/ui/WorshipCache.kt` - reads the legacy localStorage shapes back into `PrayerDay`/logs (`rafeeq_prayer_times`,
  `rfq_prayer_calendar`, `rfq_prayer_log`, `rfq_khatmah_done`, `rfq_khatmah_days`, `rfq_dhikr_counts`, `rfq_tasbeeh_*`).
- `PrayerTimesSource` seam in `WorshipScreen.kt` - the live AlAdhan fetch is not wired here; the screens fall back to the
  cached snapshot and show the legacy refresh-failure line. Needs a live impl from the foundation side.
- المصحف and الاستماع tabs are placeholders (`EmptyState("قيد البناء")`) until their screens land.
