# Recitation audio from mp3quran v4 — what was built and what is left

2026-12-21. Scope agreed with the owner through the parent agent: three gaps
only — (1) the reciter list read from the API, (2) one continuous surah file
played with the ayah highlight driven by the file's timings, including seek,
(3) download a surah's audio for offline use and delete it again.

**Not touched, on purpose:** the existing queue player
(`MushafPlaybackController`, `MediaPlayerMushafAudioEngine`), the 39-row
`MushafReciters` table, the reader's highlight rendering, and the wird /
"كمّل من هنا" resume. Everything below is additive.

## What the API really answers (verified live, 2026-12-21)

`curl` against the real endpoints; the bodies are kept in
`app/src/test/resources/mp3quran/` and are what the unit tests parse.

| Call | Answer |
| --- | --- |
| `GET https://api.mp3quran.net/v4/reciters?q=hussary` | `data[]` of `{id, code, name, name_latin, recitation_count}` |
| `GET https://api.mp3quran.net/v4/reciters?limit=200` | 200 rows + `links.next` cursor; the whole catalogue is **246 reciters in 2 pages** |
| `GET https://api.mp3quran.net/v4/recitations?reciter=mahmoud-husary` | 6 recitations: `code`, `riwayahs[].name`, `style`, `has_ayah_timings`, `coverage{complete,surahs}`, `audio{base,files{original}}` |
| `GET …/recitations/mahmoud-husary/r1/surahs/1` | `duration_ms: 57000`, `timings: [ayah, word, letter, phoneme]`, `files.original.url` |
| `GET …/surahs/1/ayah-timings` | `data.ayahs[[ayah,start_ms,end_ms]]` |
| `GET …/surahs/1/word-timings?ayah=1` | `data.words[[ayah,word,start_ms,end_ms,occurrence]]` |

Things that bite, all confirmed with a real call:

- **Base host is `api.mp3quran.net/v4`.** `mp3quran.net/api/v4` is a 404;
  `mp3quran.net/api/v3` still works but carries no word timings.
- **Audio URL comes from the payload.** For `mahmoud-husary/r1` the API answers
  `https://server13.mp3quran.net/husr/001.mp3`, while the docs example shows
  `cdn.mp3quran.net/audio/mahmoud-husary/r1/001.mp3`. Building the URL from a
  template would have worked today and broken on the next host move.
- **`links.next` is a path for the host, not the versioned base.**
  `https://api.mp3quran.net` + `/v4/reciters?limit=200&cursor=…`. Prefixing
  `API_BASE` gives `/v4/v4/reciters` and a 404 (this was hit while checking).
- **`limit` is capped at 200** (`limit must be between 1 and 200.`).
- **Not every recitation has timings.** `mishary-alafasy/r2` answers
  `has_ayah_timings: false`; the surah item then lists no `ayah` level. A
  recitation without timings still plays, it just gets no highlight.
- **Ayah 0 is the basmalah, -1 the isti'adhah.** They sound in the file but are
  not ayahs of the surah, so they are never highlighted.
- Free, no key, no account. Nothing here spends money or needs a card.

## Files added

All under `app/src/main/java/eg/rafeeq/app/mushaf/` unless noted.

| File | What it does |
| --- | --- |
| `Mp3QuranJson.kt` | Small strict JSON reader. The module's parsers stay dependency-free (org.json is a stub in unit tests), so this replaces it. |
| `Mp3QuranV4.kt` | The API client over the existing `MushafHttp` seam: reciter pages with cursor, recitations, surah audio, ayah and word timings. Parsers are public so tests feed the captured bodies straight in. |
| `Mp3QuranCatalog.kt` | The picker's list: the whole reciter list across pages, cached in the app's key/value store so it opens offline; per-reciter recitations; the chosen recitation persisted; `asReciter()` maps an API recitation onto the existing `MushafReciters.Reciter` shape, and refuses when the audio template is not the `{surah:03d}.mp3` shape the player already builds. |
| `AyahTimeline.kt` | The highlight rule: which ayah sounds at millisecond t, holding the last heard ayah across gaps, seek targets, next/previous, progress inside an ayah. |
| `SurahAudioStore.kt` | Offline storage of one surah: `<filesDir>/mushaf/audio/<recitation>/<NNN>.mp3` plus `<NNN>.json` timings, atomic writes through `.part`, refuses files under 16 KB, delete gives the space back, `storedBytes()` for a storage line. |
| `TimedSurahPlayer.kt` | Plays one surah file (the downloaded file first, else the URL from the API) with `MediaPlayer` and ticks four times a second to report the sounding ayah. Seek by ayah, next/previous. No autoplay: nothing sounds until `play()`. |
| `SurahAudioSizer.kt` | Asks the CDN how big a surah file is with a one-byte `Range` request (`206` + `Content-Range: bytes 0-0/<total>`). The API cannot say: `bytes` is null for every recitation checked, even with `?all=true`. |
| `DownloadPolicy.kt` | The download rules as code: when a press may start, when a metered connection needs a second explicit press, how a size reads, and `SurahSizeLedger`, which remembers each surah's size so the list of sizes builds itself. |

Tests: `app/src/test/java/eg/rafeeq/app/mushaf/` —
`Mp3QuranV4Test`, `Mp3QuranCatalogTest`, `AyahTimelineTest`,
`SurahAudioStoreTest`, `DownloadPolicyTest`, plus `Mp3QuranTestSupport`
(the HTTP fake and the fixture loader). 48 tests, all green.

## Download rules (the owner's decisions, 2026-12-21)

Implemented in `DownloadPolicy` + `SurahAudioStore.download`:

1. **The size is on the button before the press.** Probe with
   `HttpRangeSizeProbe().sizeBytes(url)` when the surah is shown, and render
   `DownloadPolicy.formatSize(bytes)` («182.5 ميجا»). Western digits only, as
   the app requires outside the Quran.
2. **Above 20 MB, Wi-Fi is the condition; on mobile data the person decides.**
   `DownloadPolicy.decide(size, unmetered)` answers `START`,
   `ASK_MOBILE_DATA` or `ASK_UNKNOWN_SIZE`. There is no silent block: the
   screen shows the size and an explicit "download anyway".
3. **Nothing downloads by itself.** `download()` runs only from the press.
4. **Cancel any time.** Pass `shouldContinue = { !cancelled }`; a cancel
   deletes the `.part` file and the timings, so the surah stays "not
   downloaded" and never counts as one.
5. **No lighter quality is invented.** The live payload carries
   `files.original` only (the documented `mp3_64`/`opus_48` tiers were absent
   for `mahmoud-husary/r1` and `mishary-alafasy/r1`), so the app downloads the
   original and says so if asked.
6. **Sizes are recorded as they are learned.**
   `SurahSizeLedger.record(code, surah, bytes)` after the first real download
   (and whenever the probe answers), keyed `code/NNN` under
   `rfq_surah_audio_sizes`.

### Measured sizes (live, 2026-12-21)

The CDN answers the probe; these are the numbers it gave:

| Recitation | Surah | Bytes | Reads as |
| --- | --- | --- | --- |
| `mahmoud-husary/r1` | 1 (الفاتحة) | 935,074 | 913 كيلو |
| `mahmoud-husary/r1` | 2 (البقرة) | 191,343,486 | 182.5 ميجا |
| `mishary-alafasy/r1` | 1 (الفاتحة) | 837,734 | 818 كيلو |
| `mishary-alafasy/r1` | 2 (البقرة) | 120,641,555 | 115.1 ميجا |

Only these four were probed here; the rest fill in through the probe and the
ledger at run time rather than by hammering the CDN from a script.

## Wiring for the screen (not done here)

The UI is deliberately not touched: the design belongs to Muse, and this
environment has no Android SDK, so a Compose edit here could not be compiled
even once. The native owner wires it in this order:

1. Build once per worship tab, beside the existing graph in `MushafWiring.kt`:
   ```kotlin
   val api = Mp3QuranV4(http)                       // http = MushafHttpClient()
   val catalog = Mp3QuranCatalog(api, keyValue)      // keyValue = SharedPrefsMushafKeyValue(store)
   val audioStore = SurahAudioStore.underMushafRoot(appContext.filesDir)
   val timed = TimedSurahPlayer(audioStore, api)
   ```
2. Reciter picker: `catalog.reciters(query)` for the list (already cached after
   the first success), `catalog.recitationsOf(reciterCode)` for that reciter's
   recitations, and store the pick with `catalog.selectedRecitationCode = …`.
   Rows whose `playable` is false are shown but cannot be played.
3. Play with highlight: stop the queue player first
   (`playbackController.stop()`), run `timed.load(code, surah)` off the main
   thread, then `timed.play()`; mirror its `onTimedPlaybackChanged(state, ayah,
   …)` into the reader's existing `activeAyahIndex`. `nextAyah()` /
   `previousAyah()` are the seek buttons.
4. Download, in this order and only from an explicit press:
   - size: `val size = ledger.known(code, surah) ?: probe.sizeBytes(url)?.also { ledger.record(code, surah, it) }`
     — render `DownloadPolicy.formatSize(size)` on the control;
   - permission: `DownloadPolicy.decide(size, unmetered = connectivity.isUnmetered)`
     — `ASK_MOBILE_DATA` / `ASK_UNKNOWN_SIZE` show the size and a second,
     explicit press;
   - run: `audioStore.download(code, surah, url, timingsJson, http, shouldContinue = { !cancelled })`
     where `url` is `api.surahAudio(...)`'s `files.original.url` and
     `timingsJson` is the raw body of `api.ayahTimings(...)` (kept as text so
     the offline player re-parses it);
   - cancel: flip the flag the `shouldContinue` reads;
   - delete: `audioStore.delete(code, surah)`; `audioStore.state(...)` drives
     the control's state, `audioStore.storedBytes()` the storage line.

## Not verified here (honest list)

- Nothing was compiled by Gradle and nothing ran on a device or emulator: this
  environment has no Android SDK and 1 GB of RAM. The pure-Kotlin files and the
  Android files (`TimedSurahPlayer`, `SurahAudioSizer`) were compiled with
  `kotlinc 1.9.24` against `android-36/android.jar`, and the 48 unit tests run
  green on the JVM — that is syntax and logic, not a build.
- The Wi-Fi / mobile-data check is a rule (`DownloadPolicy.decide`), not a
  call: the screen passes `unmetered` from the app's own connectivity read.
- No screenshot: the screen was not changed.
- Word-level highlighting is parsed (`word-timings`) but not drawn; it was not
  in the agreed scope.

## Open visual decisions (Muse's, not taken here)

- The download control: its shape and its states (not downloaded / downloading
  with progress / downloaded / delete), and where it sits relative to the
  existing «استماع / إيقاف» strip.
- Where the reciter picker opens from and how a reciter with several
  recitations is presented (one row with a second step, or one row each).
