# Mushaf — Native Kotlin Module: Verification, Design & User Review

**Module:** `~/workspace/rafeeq-native-work/mushaf/` (13 Kotlin files, 2,473 lines)
**Date:** 2026-12-09 · **App:** Rafeeq native, 100% Kotlin/Compose — no WebView, no hybrid
**Status:** design + code written. **Not compiled** (no kotlinc/Gradle in this VM — see §9).
**Read-only on GitHub; nothing pushed, committed or branched. Licences not questioned
(Ahmed confirmed all sent materials are licensed for reuse).**

---

## 1. Verification results — what is live and what is not

Every URL below was probed by me with curl on 2026-12-09 (HEAD or small range-GET,
`Range: bytes=0-15/0-200`). A URL counts as **verified** only when it returned real
bytes of the claimed type (PNG magic `89 50 4E 47…`, SVG `<svg`, SQLite header,
`audio/mpeg`, `application/zip` + `PK` magic). A 200 that returns HTML is a **failure**,
not a success.

### 1.1 VERIFIED LIVE — safe to ship on

| # | What | URL probed | Result (2026-12-09) |
|---|---|---|---|
| V1 | Mushaf SVG page 1, jsDelivr (pinned commit `ae5786ab…`) | `https://cdn.jsdelivr.net/gh/iamahmedgamal/MushafDatabase-Ligature-Based-SVG@ae5786ab08597f8123575dec4e774f1eca195e0f/SVG%20V1.01/001.svg` | **200, `image/svg+xml`, 202,859 bytes**, starts `<?xml …?><svg … id="Mushaf_Page_001"` |
| V2 | Same SVG, raw GitHub fallback | `https://raw.githubusercontent.com/iamahmedgamal/MushafDatabase-Ligature-Based-SVG/ae5786ab08597f8123575dec4e774f1eca195e0f/SVG%20V1.01/001.svg` | **206, `image/svg+xml`**, same bytes |
| V3 | Ayah list per page (no coordinates) | `https://api.alquran.cloud/v1/page/1/quran-uthmani` | **200, `application/json`, code 200, 7 ayahs** (Al-Fatiha) |
| V4 | Per-ayah audio, EveryAyah | `https://everyayah.com/data/Alafasy_128kbps/001001.mp3` | **206, `audio/mpeg`** |
| V5 | Per-surah audio, quranicaudio | `https://download.quranicaudio.com/quran/sa3ood_al-shuraym/001.mp3` | **206, `audio/mpeg`**, ID3 tags confirm Shuraym / Surat Al-Fatiha |
| V6 | 1441 print source ZIP, archive.org mirror | `https://archive.org/download/MushafMadinaHafsGreen1441/1441-AI-hafs.zip` | **206, `application/zip`, 466,430,736 bytes**, `PK` magic; central directory parsed: **605 entries = 604 `.ai` files** (`001___Hafs39__DM.ai` … `604___Hafs39__DM.ai`) + 1 folder |
| V7 | Prayer times (today) | `https://api.aladhan.com/v1/timingsByCity?city=Cairo&country=Egypt&method=5` | **200, `application/json`, code 200** — Fajr 05:07, Maghrib 16:55, Hijri Jumādá al-ākhirah 1448 (note: first attempt returned 302 without `-L`; the endpoint redirects, clients must follow redirects) |
| V8 | Prayer calendar (whole month) | `https://api.aladhan.com/v1/calendarByCity/2026/12?city=Cairo&country=Egypt&method=5` | **200, 31 days** |

**Consequences:** the reader ships on **V1/V2 (SVG pages) + V3 (ayah list) + V4/V5 (audio)**.
V6 is real but is **not** a page download: Adobe Illustrator files need a desktop
conversion (Illustrator/Inkscape) into per-page PNG/SVG before any app can use them.
V7/V8 power the prayer-times automation (§8). No new dependency is needed for any of these.

### 1.2 FAILED — probed, do NOT hard-code

| What was tried | Result |
|---|---|
| `files.quran.app/hafs/madani/zips/madani_1441_{1024,1260,1280,1920}.zip` (whole-edition ZIP, all widths) | **404** (BunnyCDN, origin 404) on all four |
| Same pattern for editions `madani_1440`, `madani_1439`, `madani_1421` at 1260 (Dec 9, Phase 1) | **404** |
| `…/zips/madani_1441.zip`, `…/zips/madani1441_1260.zip`, `…/zips/1441_1260.zip`, `?download=1` variant | **404** |
| Single-page guesses: `files.quran.app/hafs/madani/madani_madani_1441/1260/001.png`, `…/hafs/madani/1260/001.png` | **404** |
| `android.quran.com/images/madani_1441/1260/001.png` | **200 but `text/html` (6,318 bytes)** — a catch-all page, not a PNG |
| `cdn.islamic.network/quran/images/high-resolution/page001.png` | **403, `application/xml`** |
| ayahinfo DB guesses: `…/databases/ayahinfo/ayahinfo.db`, `…/ayahinfo_1441.db`, `…/madani_1441_ayahinfo.db`, `…/ayahinfo_1024.db`, `…/ayahinfo_1260.db`, `…/ayahinfo_1280.db`, `…/ayahinfo_1920.db`, `…/AyahInfo_1024.db`, `…/ayahinfo_1441.db.zip`, `…/hafs/databases/ayahinfo.db`, `…/hafs/databases/ayahinfo_1024.db` | **404** on every one |
| `https://files.quran.app/` (root) | **404** |
| `https://dm.qurancomplex.gov.sa/Download/1441-AI-hafs.zip` (Complex's own link, from quran_android issue #1244) | **404** (HTML page) |
| GitHub API for `quran/quran.com-images` repo listing | **rate-limited** (unauthenticated shared IP) — worked around via raw README fetch instead |

### 1.3 What the quran.com-images repo actually is

Fetched `https://raw.githubusercontent.com/quran/quran.com-images/master/README.md`
(200): it is a **generator** — Perl scripts that generate page images from King Fahd
Complex fonts, plus a database of glyph bounds. **It hosts no page images.** So there
is no "just fetch the PNGs from GitHub" path; the images live only on Quran.com's
file CDN, behind the pattern that currently 404s. The helper repo
`murtraja/quran-android-images-helper` (read via browser) confirms the file naming
(`page{NNN}.png`, resolutions 1024×1656 / 1260×2038 / 1920×3106) and the DB naming
(`AyahInfo_1024.db`) but hosts no downloads either.

**Bottom line, brutally honest: today there is NO verified live URL for Madani PNG
page images and NO verified live URL for the ayahinfo coordinate DB.** The module is
built so that both are one-line switches the day a URL verifies — and so that the app
is fully usable without either until then. Anybody claiming a working PNG URL without
a probe showing PNG magic is guessing.

---

## 2. Sources rule — compliance (Ahmed, 2026-12-09 19:40 EET)

**Rule:** all sources live ONLY in the «مصادر المعلومات» tab in the Profile. No source
line on any other page, including Mushaf screens and Mushaf settings.

**What changed vs Phase 1:** Phase 1 rendered `MUSHAF_IMAGE_SOURCE` on the Mushaf
screen (Worship.jsx L1636: the line about the mushaf + link under the Mushaf card).
The native port moves it:

- `MushafConfig.IMAGE_SOURCE_NAME / IMAGE_SOURCE_URL / IMAGE_SOURCE_TEXT_AR` still
  exist as data — but their **only consumer is the Profile «مصادر المعلومات» tab**.
  The constant's doc comment says so explicitly.
- `MushafReaderScreen.kt` renders **no attribution, no source line, no footer link**.
- `MushafSettings.kt` holds **no source text at all** (its doc comment states the rule).
- The same rule must be applied by the coordinator to every other native screen:
  if a screen currently prints a source, it moves to the Sources tab; the Sources tab
  is the single place that lists: quran.com-images (page images), AlQuran Cloud
  (ayah text), EveryAyah/quranicaudio (audio), AlAdhan (prayer times). The store
  description must also carry the quran.com-images link (licence-note requirement).

---

## 3. Kotlin files written

All under `~/workspace/rafeeq-native-work/mushaf/` (package `eg.rafeeq.app.mushaf`).
Conventions follow the native repo as instructed: **seam interfaces** (small, like
`ExpensesKeyValue`), **HTTP over `HttpURLConnection`**, **no OkHttp, no Coil, no Room,
no ExoPlayer, no new paid SDK**. Android framework use is limited to
`BitmapFactory`, `ColorMatrix`, `SQLiteDatabase` (read-only open), `MediaPlayer`
(behind a seam), and Compose UI.

| File | Lines | What it is |
|---|---|---|
| `MushafConfig.kt` | 185 | Constants + source table. Verified vs unverified URLs, width selection, `SURAH_START_PAGES` / `JUZ_START_PAGES`, attribution data (Sources tab only). |
| `MushafSeams.kt` | 79 | `MushafHttp`, `MushafKeyValue`, `MushafFileStore`, `MushafClock`, `MushafPageFormat`. |
| `MushafHttpClient.kt` | 145 | `HttpURLConnection` impl + PNG/SQLite magic checks + `MushafDiskStore` (`filesDir/mushaf/pages/…`, `…/ayahinfo/…`). |
| `MushafPageSource.kt` | 113 | One-per-process PNG probe (real PNG bytes or it never counts), SVG URLs, local-file resolution. |
| `MushafCache.kt` | 94 | Validation (PNG ≥3,000 B + magic; SVG ≥400 B + `<svg…</svg>`), counting, missing-page list, clear. |
| `MushafDownloader.kt` | 217 | Per-page fetch (PNG-if-verified else SVG), range download with skip-cached + retries, `repairMissing()` (Missing/Partial-page worker role), `downloadEditionZip()` deliberately **unimplemented until a ZIP verifies**. |
| `MushafAyahinfo.kt` | 349 | Coordinate models + `AyahinfoStore` + read-only SQLite impl (tables `ayah_glyphs` / `ayah_highlights` / `ayah_markers` / `sura_headers`, verbatim schema from the reference APK) + probe-gated DB download + AlQuran Cloud fallback (`PageMeta`, dependency-free parser). |
| `MushafReciters.kt` | 189 | Data-driven registry: the 16 Phase 1 reciters exactly (see §6), URL builders, muallim rule, 63-row extension notes. |
| `MushafPlayback.kt` | 237 | Single-player state machine + **no-autoplay rule** + queue building + `MushafAudioEngine` seam. |
| `MushafSettings.kt` | 259 | Brightness 50–100 (persisted), day/sepia/night + `ColorMatrix` port of the CSS filters, resume (`readResume` / `resumePage`), bookmarks. Same storage keys as Phase 1. |
| `MushafReader.kt` | 238 | Reader state machine: open page, prefetch next, long-press-ayah (460 ms), image tap (DB only), follow-playback page turns. |
| `MushafReaderScreen.kt` | 226 | Compose reader UI (see §5 for the artist's-eye notes + the SVG-renderer limitation). |
| `MushafAutomations.kt` | 142 | Free-automation decision logic (§8): silent prep, wird reminders, prayer-month refresh, blockers. |

---

## 4. How the pieces fit (offline-first)

1. Reader opens at `settings.resumePage()` (or last-page fallback). No audio starts.
2. `MushafPageSource.probePng()` runs once per process. Today it fails → SVG path.
3. `MushafDownloader.fetchPage()` serves from disk if valid, else downloads the SVG
   (raw GitHub → jsDelivr) and validates it; the next page is warmed in the background.
4. `MushafAyahinfo.fetchPageMeta()` gives the page's ayah list (AlQuran Cloud) for the
   ayah list, long-press-to-play, and follow-playback. If the ayahinfo DB ever verifies,
   `SqliteAyahinfoStore` adds image tap targets + word highlights — same reader, no
   UI fork.
5. Long-press an ayah row (460 ms) → `MushafPlaybackController.playFromAyah()` builds
   the per-ayah queue (primary + mirror per track) and hands it to the audio engine.
   One button toggles play/stop. Back from the reader never starts sound.
6. `MushafDownloader.repairMissing()` is the maintenance entry point: a periodic
   worker (WorkManager, free) calls it on Wi-Fi to repair partial pages and prefetch
   ahead (§8). Nothing downloads on its own.

---

## 5. Artist's-eye review — the screens this module touches

(Per Ahmed 2026-12-09 19:40: review screen by screen, zero mistakes, world-class —
the app may be handed to someone or entered in a competition.)

- **Reader screen — one page, one job.** Page + one slim top bar (surah · page · juz)
  + one control strip. No source line, no footer clutter, no competing cards. The
  page is never stretched or cropped (`ContentScale.Fit`); a PNG keeps its printed
  margins and frame — the frame is what makes it read as a mushaf, not a picture.
- **One truth per control.** Play/stop is a single button whose label always says what
  pressing it will DO ("إيقاف التلاوة" while playing). No bare icon to decode, no
  second floating stop button appearing from nowhere (that was the Phase 1 floating
  black-button bug: audio started by itself and the only stop was a mystery dot).
- **Brightness is honest.** Labelled slider, 50–100 step 5, % shown. It dims/restores
  inside the chosen mode; it never silently changes the mode. Night is the default
  (a white page at night was the original complaint).
- **Resume never lies.** «كمّل من هنا» appears only when the person actually read
  something, and opens the exact resume page — never "page 1" dressed up as a resume
  (the Phase 1 bug this ports the fix for).
- **Empty/error states say what to do.** "No saved pages yet — download the Mushaf
  once from the internet" vs "couldn't load this page — check connection and retry"
  vs a spinner. No blank white page, no dead screen (the blank «اسأل رفيق» page is
  exactly the class of bug this standard forbids).
- **Known imperfection, stated not hidden:** the night/sepia `ColorMatrix` is an
  approximation of the React CSS filters (CSS `hue-rotate` has no exact single-matrix
  equivalent). It must be compared side-by-side with the React render on a real
  device before colours are called final. Likewise the SVG page path needs the app's
  SVG renderer decision (AndroidSVG, free Apache 2.0, or build-time SVG→PNG/WebP
  conversion) — a WebView is **not** an option under the 100%-native bar, so the
  screen currently shows a clear "preparing display…" state for SVG pages rather
  than a broken image. That is a deliberate placeholder, not a finished render path.

---

## 6. Reciters — the 16, exactly as Phase 1

Ported from `~/workspace/rafeeq-phase1/src/data/worship.js` (`RECITERS`,
`RECITER_URLS`, `RECITER_MIRRORS`, `EVERYAYAH_FOLDERS`). Order preserved.

| # | id | Arabic name | Per-surah primary → mirror | EveryAyah folder |
|---|---|---|---|---|
| 1 | `ar.husary` | محمود خليل الحصري (مرتل — مناسب للتعليم) | server13.mp3quran.net/husr → cdn.mp3quran.net/audio/mahmoud-husary/r1 | Husary_128kbps |
| 2 | `ar.husary-muallim` | محمود خليل الحصري (معلّم — كلمة كلمة، للحفظ) | download.quranicaudio.com/quran/generated/husary_muallim → — | — (per-surah only) |
| 3 | `ar.minshawi` | محمد صديق المنشاوي (مرتل) | server10/minsh → muhammad-minshawi/r1 | Minshawy_Murattal_128kbps |
| 4 | `ar.abdulbasit` | عبد الباسط عبد الصمد (مرتل) | server7/basit → abdulbasit-abdulsamad/r3 | Abdul_Basit_Murattal_192kbps |
| 5 | `ar.alafasy` | مشاري راشد العفاسي (مرتل) | server8/afs → mishary-alafasy/r1 | Alafasy_128kbps |
| 6 | `ar.muaiqly` | ماهر المعيقلي (مرتل) | server12/maher → maher-muaiqly/r1 | Maher_AlMuaiqly_64kbps |
| 7 | `ar.sudais` | عبد الرحمن السديس (مرتل) | server11/sds → abdulrahman-sudais/r1 | Abdurrahmaan_As-Sudais_192kbps |
| 8 | `ar.shuraym` | سعود الشريم (مرتل) | saud-shuraim/r1 → quran/sa3ood_al-shuraym | Saood_ash-Shuraym_128kbps |
| 9 | `ar.hudhaify` | علي الحذيفي (مرتل) | ali-hudhaifi/r1 → qurancomplex/ali_hudhayfi | Hudhaify_128kbps |
| 10 | `ar.jibreel` | محمد جبريل (مرتل) | muhammad-jibreel/r1 → muhammad_jibreel/complete/reencoded | Muhammad_Jibreel_128kbps |
| 11 | `ar.ayyoub` | محمد أيوب (مرتل) | muhammad-ayyub/r1 → quran/muhammad_ayyoob | Muhammad_Ayyoub_128kbps |
| 12 | `ar.tablawi` | محمد الطبلاوي (مرتل) | muhammad-tablawi/r1 → quran/mohammad_altablawi | Mohammad_al_Tablaway_128kbps |
| 13 | `ar.ghamdi` | سعد الغامدي (مرتل) | saad-ghamdi/r1 → sa3d_al-ghaamidi/complete/128kbps | Ghamadi_40kbps |
| 14 | `ar.basfar` | عبد الله بصفر (مرتل) | abdullah-basfar/r1 → quran/abdullaah_basfar | Abdullah_Basfar_192kbps |
| 15 | `ar.dussary` | ياسر الدوسري (مرتل) | server11/yasser → yasser-dosari/r1 | Yasser_Ad-Dussary_128kbps |
| 16 | `ar.shaatree` | أبو بكر الشاطري (مرتل) | server11/shatri → abubakr-shatri/r1 | Abu_Bakr_Ash-Shaatree_128kbps |

**Muallim limitation (documented in code, not hidden):** the teacher collection serves
one file per surah (`NNN.mp3`), not per ayah. Tapping an ayah with muallim plays the
whole surah in the teacher's voice from the start. It must NEVER fall back to the
murattal Husary folder — that would play a different recitation from the one chosen.
**Extension to 63:** add one `Reciter` row per person from
`~/workspace/rafeeq-review/apk-quran/reciters-inventory.csv` (89 folders). Do NOT add
the two uncertain identities (`fares`, probably Fares Abbad; `mokhtasar_asmari`)
until confirmed — a wrong name on a reciter is worse than a missing reciter.

---

## 7. Phase 1 React code ported — file:line references

| Native piece | Phase 1 source |
|---|---|
| SVG source, pinned commit, jsDelivr+raw fallback, `MUSHAF_PAGE_SIZE`, `JUZ_START_PAGES`, `SURAH_START_PAGES`, `surahForPage`/`juzForPage` | `src/utils/mushafCache.js` L1–40, L100–130 |
| PNG probe-gating (probe once, real-PNG-bytes-only, never hard-code), candidate list, `mushafPngWidth` bands | `src/utils/mushafCache.js` L44–130 (incl. the 2026-12-09 verification note) |
| Cache validation, count, clear, range download with skip-cached + retry | `src/utils/mushafCache.js` L280–420 (`getCachedMushafBlobUrl`, `isMushafPageCached`, `fetchAndCacheMushafPage`, `downloadMushafRange`, `countCachedMushafPages`, `clearMushafCache`) |
| Brightness 50–100 persisted, multiplies the mode filter | `src/components/Worship.jsx` L149–165 (`mushafBrightness`, `setBrightness`, `pageImgFilter`) + L1559–1576 (slider UI) |
| Reader mode default night | `src/components/Worship.jsx` L140–148 |
| Page load + warm next page | `src/components/Worship.jsx` L430–460 |
| Long-press ayah → play, 460 ms | `src/components/Worship.jsx` L1282–1290, L1381–1386, L1416–1421 |
| "Play from the start of this page" + single play/stop toggle; image has no per-ayah tap zones without the ayahinfo DB | `src/components/Worship.jsx` L1548–1560 |
| Resume: label, destination, "never substitute lastPage" rule | `src/components/Worship.jsx` L1172–1177, L1610–1613; `src/utils/wirdResume.js` L122–160 (`readWirdResume`, `wirdResumePage`, `markWirdRead`) |
| No-autoplay: paused track adopted as paused, resume only via explicit call, nothing starts on mount/Back | `src/utils/quranPlayer.js` (esp. `playRecitation` live-adopt block, `resumeRecitation` guard, `syncWithService`) |
| Single player, queue top-up without duplicates, adopt-same-track | `src/utils/quranPlayer.js` (`playRecitation`, `appendRecitationQueue`, `syncWithService`, `setRecitationHandlers`) |
| 16 reciters + URL builders + muallim rule | `src/data/worship.js` (`RECITERS`, `RECITER_URLS`, `RECITER_MIRRORS`, `EVERYAYAH_FOLDERS`, `surahAudioUrls`, `buildEveryAyahUrls`) |
| Ayah list per page (fallback while DB is unverified) | `src/components/Worship.jsx` L401–430 (`ensurePageMeta` → AlQuran Cloud page API) |

---

## 8. Free automations (Ahmed, 2026-12-09 19:41 EET)

All free, no paid subscriptions, nothing Play-blocking. Decision logic lives in
`MushafAutomations.kt`; scheduling (WorkManager periodic work / AlarmManager) lives
in the app module — WorkManager is free AndroidX and Play-safe.

### A1. Silent offline prep — next pages + current surah audio, Wi-Fi only
- **Does:** prefetch the next 10 pages after the resume page + the current surah's
  per-ayah audio for the selected reciter, so the reader works offline without the
  user ever asking. Skips anything already cached.
- **Gates (all must hold):** Wi-Fi connected · battery not low · user hasn't disabled
  auto-download. **Never on mobile data** — a 604-page download on a metered
  connection is the kind of surprise that gets an app uninstalled.
- **Sources:** page SVGs verified live (V1/V2); audio verified live (V4/V5). **No blocker.**
- **Caveat:** PNG-page prefetch is **blocked** on the unverified PNG URL (§1.2) —
  the prep only handles verified SVG pages until a PNG pattern verifies.

### A2. Daily wird + resume reminder — one quiet nudge, never a nag
- **Does:** one notification a day at the user's chosen hour (default after Fajr):
  "وردك اليومي بانتظارك — كمّل من صفحة X", deep-linking to the resume page.
- **Gates:** reminders enabled · notifications actually allowed (channel +
  `POST_NOTIFICATIONS` checked first, silently skipped if denied) · user has NOT
  read today. Opening the reader cancels the day's reminder.
- **Explicit non-goals:** no streak-shaming ("فاتك 3 أيام"), no repeated nudges, no
  reminder while already reading, no sound/vibration escalation.
- **Sources:** needs nothing external (resume page + clock). **No blocker.**

### A3. New-month prayer-times refresh — automatic, invisible
- **Does:** on app start (when cached month ≠ current month) + monthly periodic run,
  fetch the month's timings for the saved city/method and replace the cache. The
  Hijri month-start comes from the same response.
- **Source:** AlAdhan `calendarByCity` — **verified live (V8)**: 200, 31 days for
  2026/12 Cairo, no key, no quota that matters for one user. **No blocker.**
- **Fallback:** on fetch failure the previous month stays and the next start retries —
  the user never sees a blank prayer screen.

### Blockers recorded honestly (not assumed away)
1. **PNG automation blocked** on the unverified files.quran.app URL (§1.2).
2. **Tap-on-image / word-highlight automation blocked** on the unverified ayahinfo DB URL.
3. **Exact prayer alarms (Android 12+)** need the user to grant `SCHEDULE_EXACT_ALARM`
   (a system settings toggle, not a Play policy problem). If denied, alarms fall back
   to inexact windows — the automation still works, just less punctual. UX caveat, not a blocker.
4. **Doze / App Standby** can defer WorkManager runs; maintenance windows are "within
   the next day", never "at exactly 03:00". The design promises "soon", never a sharp time.

---

## 9. User-perspective review — what the reader will love, hate, and what must improve

(Per Ahmed: after the technical work, sit in the user's seat.)

**What the user will love**
- Opening the Mushaf and being exactly where they stopped — page, surah, even the
  ayah — with one «كمّل من هنا». No setup, no re-finding their place.
- Long-press an ayah and it just reads from there. That is the interaction Ahmed
  asked for, and it works from the ayah list with zero new learning.
- Night mode by default: a white page at 2 a.m. was the original complaint, and it
  is gone. The brightness slider lets them dim the page without touching the mode.
- It works on the metro with no signal: pages and the current surah were already
  fetched quietly on Wi-Fi. Offline is the normal case, not a special mode.
- One play/stop button that always says what it will do. No mystery floating dot,
  no audio that starts by itself after pressing Back.

**What the user will hate (if we ship it as-is)**
- **The SVG page is not a printed page.** The ligature SVG is clean, but it is not
  the Madani print the user knows — no printed frame, no familiar margins, and the
  words sit differently. A user comparing it with the Quran app will feel the
  difference in the first second. This is the single biggest experience gap, and it
  is entirely caused by the unverified PNG URL (§1.2). Until PNGs verify, be honest
  in the UI: it is a readable mushaf, not the printed one.
- **Tapping the page does nothing.** On the Quran app you tap an ayah and it plays.
  Here, without the ayahinfo DB, a tap on the image is dead — only the list rows
  respond. A user will tap the image first (it is the obvious thing) and conclude
  the feature is broken. Mitigation shipped: the ayah list is always visible under
  the page, and the "play from the start of this page" button is prominent. But it
  is a mitigation, not a fix — the fix is the DB URL.
- **First open is a download, not a read.** 604 SVG pages fetched one by one on
  first use is slow on a weak connection, and the progress bar is the user's first
  impression. The silent prep (§8 A1) helps only after the first read. A whole-Mushaf
  "download once" that resumes after interruption (it does — skip-cached) must be
  offered up front, plainly, before the user opens page 1.
- **Sixteen reciters is a short shelf.** The reference app has 63. A user whose
  sheikh is not in the 16 will notice immediately. The registry makes adding the
  rest a data change — it should be done before launch, not "later".

**What must improve before this is world-class**
1. Verify a PNG source (or finish the desktop conversion of the archive.org `.ai`
   files into hosted per-page PNGs) — this one change fixes the look, the feel, and
   the tap-to-play story at once.
2. Verify an ayahinfo DB source — or generate the coordinates from the converted
   pages (the `quran/ayah-detection` approach) and host the DB with the images.
3. Decide the SVG renderer (AndroidSVG vs build-time conversion) and compare the
   night/sepia matrices with the React render on a real device — colours are not
   final until seen on hardware.
4. Add the remaining 47 reciters from the inventory CSV (minus the 2 uncertain names).
5. Real-device pass: long-press timing in the hand, page-turn prefetch on 3G, audio
   continuing with the screen locked and its notification stop, Back-button behaviour
   from every reader state, and the resume flow on a fresh install.

---

## 10. What still needs a real device or a verified URL

- **A verified PNG page-image URL** — the single most important missing fact. Until
  then the reader renders SVG, not the printed Madani page.
- **A verified ayahinfo DB URL** — until then, no tap-on-image, no word highlighting.
- **SVG rendering decision + on-device colour check** (see §5).
- **Compilation + tests.** These files were written in a VM with no kotlinc/Gradle:
  they have not been compiled, and the `MushafAyahinfo.parsePageAyahs` hand-rolled
  JSON parser has not been run against a live AlQuran Cloud response. The coordinator
  must compile the module, run the parser against the real response, and add JVM
  tests for: PNG-magic rejection of the android.quran.com HTML catch-all, the
  no-autoplay state machine, the muallim per-surah rule, resume-page edge cases
  (fresh install → null, page 1 + no bookmarks → null), and the brightness clamp.
- **Real-device verification:** audio with the screen locked, notification stop,
  long-press feel, page prefetch, and the full download on a mid-range phone.
- **The 1441 `.ai` conversion** (if chosen as the PNG path): a desktop job —
  convert 604 `.ai` files to PNG at 1024/1260/1280/1920, host them, verify one
  per-page URL with PNG magic, then add the pattern to `MushafConfig.pngPageCandidates()`.
  The probe enables it by itself; no code change beyond that one line.
