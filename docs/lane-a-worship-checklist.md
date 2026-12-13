# Lane A - Worship: per-screen checklist

Source of truth: legacy repo `iamahmedgamal/Rafeeq` at 2.10.59 (`src/components/Worship.jsx`, Phase 1).
Line references below are to that file unless stated. A screen counts closed only when every row in
its table is matched, the string diff is 0, the logic it uses has a parity case, and light/dark renders
are checked. Anything marked DEVICE-ONLY cannot be verified without a phone and is never reported done.

Entry: `lanes/WorshipLane.kt` (tabId `worship`, Ask FAB hidden - legacy hides it on this tab).
Sub-tabs (Worship.jsx:1116-1117): المواقيت · المصحف · الأذكار · الاستماع · المسبحة.

## 1. المواقيت (prayers)

| # | Item | Legacy |
|---|------|--------|
| 1.1 | Thin top strip (home screen, `HomeHub.jsx:349-351`, `data-testid="home-prayer-strip"`): a slim light strip UNDER the prayer card (not inside it, not gated on `worshipActive`) — shows when `showStrip \|\| homeRate`, so the dollar shows even with worship closed and no empty prayer card. Place + temperature on one end (a button opening the prayer-times / city screen); the dollar on the other end (`data-testid="home-rate-row"`, same handler as the old row: `openPortal('abroad', {section:'currency'})`, reads «دولار = 54.09 ج.م» with full `aria-label` «سعر الدولار النهارده»). The dollar number keeps the brand-ink colour. Style (`.rf-prayer-strip`, `index.css:406-417`): white/transparent background, 1px border, 20px radius, 34px height, 13px font. No Nile fill, no skyline. Order under the card: strip, then the wird row (item 6), then the upcoming-trip row | HomeHub 349-351 |
| 1.1a | Next-prayer card (prayer tab): label «الصلاة الجاية: {label}», countdown `remainingAr(minsLeft)`, progress bar width = pct, bar colour amber when minsLeft <= 15; the bar itself is drawn in `Worship.jsx:1722-1733` (next-prayer name + minutes left + percentage bar, `progress` from `getDatedPrayerState` at `:1165`) | 1240-1252, 1722-1733 |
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
| 1.14 | DELETED (Phase 1 item 13 — Ahmed's sources rule): the «مصدر المواقيت» details block does NOT live on the prayer screen. Its content moved to the Sources page — see «Sources page (مصادر المعلومات)» below. No source line on any screen except that tab. | — |
| 1.15 | Fasting reminder line (`HomeHub.jsx:337-342`, `data-testid="home-fasting-reminder"`, e.g. «صيام غدًا»): sits UNDER the progress bar inside the home prayer card — the bar carries `mt-auto`, so the fasting line is at the bottom of the card, below the bar. The fasting logic itself is `getFastingReminder` (64 parity cases). The prayer tab also shows the fasting card (title + detail). | HomeHub 337-342; Worship 1299-1304 |
| 1.16 | Khatma planner: 15/30/60 picker, «{n} صفحة يومياً (حوالي {m} صفحات بعد كل صلاة)», progress «صفحة {p} من 604 ({pct}%)», today toggle «علّم إني خلّصت ورد النهاردة» / «✓ خلّصت ورد النهاردة», streak «{n} يوم/أيام ورا بعض», optional daily reminder time with «اضغط لتحديد الوقت» hint and «إلغاء» | 1300-1320 |
| 1.17 | Prayer log: «{done} / 5 فروض», five toggle tiles, month grid with `startWeekday` padding and per-day colours (5/5 brand, partial mint, none cream) | 1322-1345 |
| 1.18 | Storage keys: `rfq_prayer_log`, `rfq_khatmah_done` (trimmed to newest 400 keys), `rfq_khatmah_days`, `rfq_khatmah_remind`, `rafeeq_prayer_city`, `rafeeq_prayer_city_mode`, `rafeeq_prayer_times`, `rfq_prayer_calendar` | 145-191 |

States: loading (no cache), cached, error+retry, GPS denied, GPS unavailable, notifications denied,
empty log (month grid all cream). Offline: cached snapshot renders; refresh line appears.

## 2. المصحف (quran)

| # | Item | Legacy |
|---|------|--------|
| 2.1 | Offline banner «المصحف كامل، أوفلاين بعد أول تحميل» + «تحميل المصحف كاملاً», hidden once anything is cached or a download runs | 1121-1127 |
| 2.2 | Resume card: «استكمال القراءة والتدبر», `{surah} · صفحة {page}`, «{n} صفحة محفوظة أوفلاين» or «حمّل جزءاً للقراءة بدون إنترنت», buttons «التفسير الميسر», «إعدادات والتحميل»/«إخفاء الإعدادات», «كمّل من هنا» — the button opens `wirdResumePage()` (the single source of truth for the resume page, 10 parity cases), NEVER `lastPage` (which defaults to 1 = Al-Fatiha). `lastPage` is only the fallback when `wirdResumePage()` returns 0 (never read). The tafsir button opens the tafsir of the resume page too. The home wird row (item 6) is the same button as a standalone row under the thin strip (`HomeHub.jsx:354-360`, `rf-trip-row` weight like «مشوار قادم», same `data-testid="wird-resume"` and handler). | 1128-1140; Worship 1613, 1624 |
| 2.3 | DELETED (Phase 1 item 13 — Ahmed's sources rule): the source line «المصدر: مصحف المدينة المنورة …» does NOT live in the Mushaf tab. Its content moved to the Sources page — see «Sources page (مصادر المعلومات)» below (`MUSHAF_IMAGE_SOURCE`, shown in Mushaf settings + the Sources page only). No source line on any screen except that tab. | — |
| 2.4 | Tools row: reciter select (16 — Phase 1: الحصري مرتّل + الحصري معلّم «كلمة كلمة، للحفظ» + المنشاوي + عبد الباسط + العفاسي + المعيقلي + السديس + الشريم + الحذيفي + جبريل + أيوب + الطبلاوي + الغامدي + بصفر + الدوسري + الشاطري; primary + mirror surah URLs and EveryAyah ayah URLs per reciter, 38 parity cases), page jump 1-604 with «فتح» | 1142-1147 |
| 2.5 | Download block: juz select 1-30, «تحميل الجزء», «تحميل المصحف كاملاً», «إيقاف» while busy, cache clear icon, progress «تم تحميل {done} من {total} صفحة (تعذر {failed})». PNG page images are probe-gated only (`probeMushafPng()`: once per session, 5s cap, page 1, real PNG bytes — content-type `image/png` + PNG magic — required): NO live PNG URL is verified (files.quran.app 404, cdn.islamic.network 403, android.quran.com returns HTML), so SVG (jsDelivr, `MUSHAF_CDN_BASE`) is the live path. A PNG page, once a probe enables it, is stored in the same cache (`rafeeq-mushaf-v12_1`) and shown with its full printed margins — `cropMushafSvg` is never applied to it. To switch on a verified URL later: one line in `mushafPngPageCandidates()`; the probe enables it by itself. 25 parity cases pin the probe contract (candidates / template / width / cache key), never a URL. | 1149-1180 |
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

## Sources page (مصادر المعلومات) — the ONLY place sources live

Ahmed's rule (Phase 1 item 13): ALL sources live ONLY in the «مصادر المعلومات» tab in
Profile. NO source line on any other screen — not on the prayer screen, not in the Mushaf,
not inside any card, not in first aid, not in Q&A. The items below were MOVED here from
screens that used to carry them; deleting the screen line and adding the row here is one
change, not two. (Spec for the native port: the page does not exist in the slice yet — the
section is `SourcesPage.jsx` in 2.10.59, sections below are its `data-testid`s.)

| # | Moved from | Sources-page row (2.10.59) |
|---|-----------|----------------------------|
| S1 | Prayer screen, old item 1.14 («مصدر المواقيت» details block) | Worship section (`sources-worship`): the prayer-times source — الهيئة المصرية العامة للمساحة عبر AlAdhan — as a row in the worship section, with its read date. The method line on the prayer screen («المواقيت حسب طريقة …») stays: it names the calculation method, it is not a source line. |
| S2 | Mushaf tab, old item 2.3 («المصدر: مصحف المدينة المنورة …») | Worship section, row «صور صفحات المصحف»: `MUSHAF_IMAGE_SOURCE` verbatim — «صور صفحات مصحف المدينة (طبعة 1441هـ) من مشروع quran.com-images — مجمع الملك فهد لطباعة المصحف الشريف», link `https://github.com/quran/quran.com-images` — plus the note «صور الصفحات لا تُستخدم إلا بعد تحقق حي من المصدر؛ والصفحات المرسومة (SVG) هي المسار الحي حتى ذلك الحين.» The same attribution also shows in Mushaf settings (`Worship.jsx:1636`) — settings are the one other place it is allowed, because that is where the image source is chosen. The worship section's other two rows: «نص المصحف» (King Fahd Complex via AlQuran Cloud API) and «صفحة مصحف المدينة» (Madinah mushaf, Uthmani script, verse-by-verse recitation, Muyassar + Jalalayn tafsir). |
| S3 | Schools list (Phase 1 item 25) | Schools section (`sources-schools`, `sources-schools-egyptschools`): «مصدر الدليل: EgyptSchools.info — دليل المدارس المصرية» (`https://egyptschools.info/`), with the row count and read day computed from the lazy chunk when the section opens (821 rows), plus «تواريخ صفحات المصدر متفاوتة — المصروفات والتفاصيل بتتغير، راجع المدرسة.» Old/unconfirmed numbers stay labelled, never verified. |
| S4 | First-aid guide cards (`docs/family-firstaid-qa-gaps.md` §4.1 ج) | Family section: each first-aid guide's source line moves here as a row (guide name + source + read date). The cards themselves keep the amber warning panel and the steps — the source line goes, the safety content stays. The burns-cooling conflict (10–15 min per the Egyptian source vs ~20 min per WHO) is a content decision, still open — it is NOT settled by moving the line. |
| S5 | Parenting Q&A cards (`docs/family-firstaid-qa-gaps.md` §4.1 د) | Family section: each Q&A item's source (source date + source link) moves here as a row. What STAYS on the card: the «مُعدَّل يدويًا ولم يُؤكَّد بعد» warning — that is a safety warning about the text, not a source citation — and the «مصدر التعديل» link text inside the sentence (an edit-history record, `sourceNote`, not a citation); but the LINK itself lives here, not on the card. The unconfirmed sentence must still match legacy word for word. |
| S6 | Daily cards (Phase 1 item 12) | No source line inside any card, and no «المصدر» link under any card — the card PNG footer is brand-only (divider + logo + «رفيق \| Rafeeq»). Card sources live here: dua cards point at their public page (`rafeeq-eg.pages.dev/?card=dua-<slug>`), advice at theirs, ayah cards at `quran.com/<surah>/<ayah>`. |

Edge cases (decided, not deleted):
- The schools load-error line («مدارس egyptschools.info ما اتحمّلتش.», `docs/benchmark-spec.md:98`) names a source outside the Sources tab. It is an error diagnostic (which directory failed to load), not a citation — but it still names the source verbatim. RECOMMENDATION (open, needs Ahmed's explicit call): reword to «دليل المدارس ما اتحمّلتش.» with no domain name, or keep it as an explicit diagnostic exception. Do not decide silently.
- Code comments naming sources (`native/parity/legacy/billCalc.mjs` — «المصدر: وزارة الكهرباء / المصري اليوم») are not UI and are NOT violations; leave them.

## Cross-cutting

- RTL, Arabic-Indic digits forbidden (Latin digits everywhere), light/dark/320dp.
- Adhan scheduling and the notification sheet (quiet hours, tone) live in `utils/notificationPrefs.js`
  and `App.jsx`; the pure adhan logic is mirrored at `native/parity/legacy/src/utils/notificationPrefs.js`
  (3 muezzins, `adhanSoundFor` / `adhanChannelFor`, default = phone system tone, Afasy Fajr-only)
  with 79 parity cases (`native/parity/notifications/`). The Capacitor scheduling, previews and
  permission flows are DEVICE-ONLY for delivery; the bundled ogg files must also sit in
  `app/src/main/res/raw/` or a muezzin channel silently falls back to the system tone.
- The home date/countdown generator (`native/parity/home/gen.js`) is fixed at 2.10.59: it imports
  the vendored `native/parity/legacy/src/utils/dateFormat.js` (the old absolute
  `/home/sandbox/rawi-native/...` path is gone) and uses `arDateTime` — `dmyTime` no longer
  exists in 2.10.59. Run with `TZ=Africa/Cairo`.
- Qibla is NOT shipped by design: `tests/radio_qibla_349.test.mjs` asserts no QiblaCard exists
  («no live compass proven on a device»). `calcQiblaAngle` is ported and tested but has no screen.

## Closed so far

Logic only (0 screens closed, no build box on this machine):
`PrayerCalendar`, `WorshipHelpers`, `MushafIndex`, `WorshipDateFormat`, `PrayerCities`, `Khatma`,
`WirdResumeReader` - 1600 parity cases in `native/parity/worship/out/js.json` (2.10.59 baseline:
1511 old cases, minus the 17-case `pngUrl` family that pinned a dead URL, plus 106 new cases —
probe-gated PNG contract, 16 reciters, `wirdResumePage()`/`wirdSurahLabel`, new dateFormat
helpers, mushaf ink-box framing). Against the committed `out/kt.json` (stale, from the 2.10.53
run): 1492/1617 match — every pre-existing family matches except `cropMushafSvg` 3/5 (Phase 1's
new framing: `data-mushaf-frame` mark, no `preserveAspectRatio`), and the 106 new cases plus
the 17 removed `pngUrl` cases have no Kotlin counterpart yet. The Kotlin port must be updated
once `app/` lands; `run-worship-parity.sh` cannot run until then (it compiles `app/src/...`).
New 2.10.59 baselines (js.json only, no Kotlin port yet — the port is future work, not a pass):
services 53 cases (`native/parity/services/`, staged case→type→checklist, age 15, under-15
notice-only), notifications/adhan 79 (`native/parity/notifications/`), places 41
(`native/parity/places/`, direct map links, no «search in map»), daily cards 40
(`native/parity/daily-cards/`, 114 = 40 dua + 50 advice + 24 ayah, 0 fee/doc cards).
Expenses unchanged: 127/127 still green (`native/parity/compare.mjs native/parity/expenses`).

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
