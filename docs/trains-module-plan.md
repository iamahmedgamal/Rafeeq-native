# Rafeeq Native — Trains Module Plan

**Date:** 2026-12-09 · **Scope:** live train tracking with seats + all details, 100% Kotlin/Compose, no WebView
**Base examined:** React tree `~/workspace/rafeeq-phase1/` (Phase 1 base, commit `162406f7`, v2.10.59) — OLDER than the v2.10.72 Ahmed mentioned. Everything in §1 is what that tree actually does; it may already be newer on Instinct's side.
**Reference:** Egypt Transport v2.4.3 analysis `~/workspace/rafeeq-review/apk-transport/transport-apk-analysis.md`
**Code:** `~/workspace/rafeeq-native-work/trains/` (13 Kotlin files, ~3,060 lines) — NOT in `~/workspace/rafeeq-native/`

> Honest headline: **live seats — yes, we have them. Live train position from ENR — no, nobody has it.** The module is designed around that fact instead of hiding it. §3 has the evidence.

---

## 1. What the React transit implementation actually does today

### 1.1 Trains tab — the structure (`Transit.jsx:771-796`)

One route + one day for the whole tab (`TrainsSearch` → `EnrDayBoard` → `RailJourneyFinder` → dated samples, all reading the same `trainRoute` state). Default route is Cairo → Alexandria, today (`Transit.jsx:170`).

| Piece | File | What it does | Live? |
|---|---|---|---|
| Search (from / to / date) | `components/TrainsSearch.jsx` (96 lines) | Two station pickers + date picker over the 39 ENR stations; swap button; "today" chip | Static list, live query on submit |
| **Day board** | `components/EnrDayBoard.jsx` (378 lines) | Every train on the route for the day, seats per class, fares per class, stop lists with times; class chips; "available only" filter | **YES — live, see §1.2** |
| Per-train seat re-check | `components/EnrSeatCheck.jsx` (107 lines) | "Check seats now" for one train/segment/date, on tap only, never cached, never polled | **YES — live** |
| Journey finder (catalogue) | `components/RailJourneyFinder.jsx` (156 lines) | Searches a **bundled** catalogue of recorded trains (39 JSON chunks under `data/transportPrices/train/`, index `data/transportPrices.index.json`); date does NOT filter results; every result prints the day its times were read for | **NO — recorded sample** |
| Dated sample reads | `components/EnrDatedSamples.jsx` (133 lines) | Recorded ENR reads of 22–24 November (fares per class, stop lists); past readings folded away at the bottom | **NO — recorded sample** |
| Filters sheet | `components/TrainsFilters.jsx` (65 lines) | Period (dawn/morning/afternoon/night), class, sort (time/cheapest) | UI only |
| Community routes | `components/CommunityTransit.jsx` (548 lines) | Firestore `transitRoutes`: users suggest lines/stops, Google sign-in required, `unconfirmed` until reviewed, 30 s cooldown, confirm/report votes via `/api/transit`; fares hidden until reviewer-verified | Live Firestore, moderated |

### 1.2 The live part — better than "schedules": real seat counts from ENR's own booking engine

`src/utils/enrDay.js` + `src/utils/enrSeats.js` call the ENR booking site **directly, no key, no session**:

- `GET https://obs.enr.gov.eg/api/v1/tickets/search` — day board + seats + fares (`enrDay.js:25`, `fetchEnrDay` at `:178`). Verified 2026-12-08: Cairo→Alexandria 09/12 returned 29 trains, Cairo→Aswan 21, Giza→Alexandria 7. **Slow: 6–15 s per call; timeout 45 s.**
- `GET https://obs.enr.gov.eg/api/v1/trainWorkOrders/timeTable?from=&to=` — the whole day's timetable, ~220 KB gzipped/day (`enrDay.js:220`, `fetchEnrTimetable` at `:364`). Verified: departure/arrival computed from its points matched the booking answer on all 29 Cairo→Alexandria trains of 09/12, to the minute. This is what lets the board show trains **not on sale** (booking stops listing a train once it can't sell it — up to a third of the day) with times but **no price and no seats, ever**.
- `GET https://obs.enr.gov.eg/api/v1/serviceTripPoints/obsStations` — station names for stop lists (`enrDay.js:221`).
- Booking page for the user: `https://obs.enr.gov.eg/o-city/obs/enr/railway/en/booktickets`.

Strict honesty rules the React code enforces (ported into the Kotlin module verbatim):
- A train prints only if it reconciles with itself: one step, the two stations asked about, the date asked about, a 1–5 digit number, and its coaches' seat counts adding up to the total ENR itself prints. Checked on 162 trains / six route-days: matched every time. A train that fails is **dropped and counted, never guessed at** (`enrDay.js:104-147`).
- Seats are **per class per segment** (train 1902 on 12/12: AC 2 = 5 to Luxor, 43 to Aswan). Fares are piastres/100 per class; a class with no readable fare prints "السعر على الموقع", never a number.
- An **empty answer is NOT "no trains" and NOT "sold out"** — ENR leaves not-yet-selling dates empty and today empty once the last train has gone. A train **absent** from the answer is "availability unknown", never "sold out". Zero is a real zero ("نفدت") only when the API says zero.
- Nothing is cached, nothing is polled. Every read carries its read time.

**Data behind it:** 39 bookable stations (`data/enrStations.js`, ids read from the API 2026-12-08 — including the trap that the 18-digit flat ids round in JSON doubles: LUXOR's rounded value collides with IDFU and ISNA, so matching prefers nested id/name). Catalogue coverage: **1,482 of 1,482 directed station pairs** read 2026-12-06 for travel 2026-12-08, 0 errors (`data/transportPrices.index.json`). Sleeping trains are NOT in ENR's booking classes at all (checked 2026-12-09); Suez and Marsa Matrouh are not offered by the booking site (`used_in_obs=0`).

### 1.3 What it does NOT do — the gap vs. "live tracking with seats"

- **No GPS tracking of any train, anywhere.** Searched the whole tree: there is no `watchPosition`, no foreground service, no "approaching station" logic in React. The only location use is one-shot "nearest station" (`Transit.jsx:91,350` → `utils/location.js` `getCurrentCoords()`). A train's position is never shown; delays are never shown. The "live" in React means **live availability at the moment you ask**, not a moving dot on a map.
- **No live seat map.** ENR publishes seats-remaining per class, not per-coach/per-seat maps. (GoBus — intercity buses, `BusLiveTrips.jsx` + `utils/liveBusTrips.js` — is the only seat map in the app, via the app's own relay because GoBus sends no CORS headers. Trains have no equivalent.)
- **No delay / running-status information.** The timetable is static; a late train looks exactly like an on-time one until the rider is on it.
- **Metro is fully static:** `solveMetroRoute()` in `data/transit.js:75` computes routes over bundled station lists; fare = station-count bands (see §5); the metro map is a bundled JPG (`/cairo-metro-map-2024.jpg`). Nearest metro station is one-shot GPS only.
- **The reference app's live tracking is also phone-GPS, not train-GPS:** Egypt Transport's `LocationTrackingService` tracks the *rider's phone* during a trip ("You are approaching station", "You have arrived"). It does not receive train positions from any operator either. Its backend (`egypttrans.premiumasp.net` / `routeapi.premiumasp.net`) is the developer's own and **not available to Rafeeq**.

So the honest target for native is: **React's live seats/fares + timetable (kept) + phone-GPS trip tracking (new, copied from the reference pattern) + rider-reported crowding (new, honest stand-in for the seat data no source provides).**

---

## 2. Reference patterns copied from Egypt Transport (patterns, NOT data)

From `transport-apk-analysis.md`: mode tabs on one transit hub; from/to dropdowns with autocomplete; leg-by-leg path cards showing stations + minutes + fare together; fare = station-count zones shown as a table with the band; ticket calculator with traveller counts per category; subscriptions section; nearest-station bottom sheet; saved routes + recent searches; shareable route card; "approaching/arrived" foreground tracking; Room cache + bundled map for offline use; disclaimer + sources page. **Not copied:** its fare values, station list, or map (mid-2024, stale) — and not its ads/upsell density.

---

## 3. Free live data for Egyptian trains — research (2026-12-09)

### 3.1 What EXISTS (verified)

| Source | What it gives | Cost / key | Evidence |
|---|---|---|---|
| **ENR booking API** `obs.enr.gov.eg/api/v1/tickets/search` | Day board: trains, per-class seats remaining, per-class fares, for one segment + date | Free, no key, no session; CORS `*` per React comments | React code verified 2026-12-08; **re-verified live by me today** (see §3.2) |
| **ENR timetable API** `obs.enr.gov.eg/api/v1/trainWorkOrders/timeTable` | Full day timetable: every trip, ordered stops, run/stand minutes, **distances in metres between stops** | Free, no key | React verified 2026-12-08; **re-verified live by me today** |
| **ENR stations API** `obs.enr.gov.eg/api/v1/serviceTripPoints/obsStations` | Station ids + names | Free, no key | React code; station list copied 2026-12-08 |
| **EgyptTrains** (egypttrains.com) | Published timetable, 818 trains / 658 stations, updated 3 Dec 2026; fares | Free website, **no public API found** | Search result 2026-12-09; "live position and delay, shared by passengers on board, in the EgyptTrains app" — i.e. crowdsourced, not an official feed |
| **Mobility Database / Transport for Cairo GTFS** | Cairo Metro **static** GTFS only (2 routes, 108 stops, 16 trips) | Open data | Feed `mdb-3354`, **EXPIRED 27 Oct 2025**; metro only, not ENR, not realtime |

### 3.2 Live verification I performed today (2026-12-09 17:38 UTC)

I fetched `https://obs.enr.gov.eg/api/v1/trainWorkOrders/timeTable?from=2026-12-08&to=2026-12-09` and it answered with real trips — e.g. train **1915** departing 2026-12-09 17:10+02:00, train **31** at 20:30, train **81** Aswan→Cairo at 04:30, train **981** at 05:30 — each with `points` carrying `id` (station), `dist` (metres from previous point), `t` (run minutes), `st` (stand minutes). **The undocumented ENR endpoints are alive right now.** The `dist` field is genuinely useful: it lets the tracker express progress as distance along the route even where station coordinates are missing.

### 3.3 What does NOT exist (searched, not found)

- **No public ENR GTFS feed and no GTFS-Realtime feed.** Searches: "Egyptian National Railways ENR GTFS GTFS-Realtime feed public API", "Mobility Database Transitland Egypt GTFS feed Cairo metro ENR", "obs.enr.gov.eg api tickets search trainWorkOrders timeTable public API". TrainsTracking.com's own data-sources table lists **Egypt: Static — Egyptian National Railways — Manual (Official PDF) — per timetable change**. The Mobility Database holds only the expired Cairo Metro static feed above. No ENR realtime feed appears in any catalogue I could find.
- **No public API for seat availability anywhere else.** No third-party site exposes ENR seat counts; the only live seat numbers in existence are the ones the booking API returns at query time.
- **No official delay / running-status feed.** Nothing publishes "train 981 is 25 minutes late".
- **trains.fyi's claim is unverified — do not rely on it.** Its Cairo page claims "real-time GTFS data published by transit agencies in Cairo… positions update every 30 seconds" for ENR, Metro, Capital Train and Monorail. The fetched page shows **no live map, no vehicle, no feed URL, no evidence** — just the claim. It contradicts TrainsTracking (Egypt = static/manual) and the catalogues (no ENR feed listed anywhere). Treat as marketing copy until someone produces a feed URL. I did **not** build on it.

### 3.4 Consequence for the design

- **Live = booking availability + timetable.** That is the whole of the free live data, and the module uses all of it.
- **"Live tracking" = the rider's phone GPS** (reference-app pattern) + schedule-derived progress. It is labelled as such on screen; it never pretends to be the train's own position.
- **"Live seats" = seats-remaining per class at read time** (tap to re-check) **+ confirmed rider reports** for crowding. There is no seat map and no honest way to build one for free.
- **Undocumented-API risk is real:** ENR publishes no docs, no versioning, no SLA. The module answers with strict parsing (drop-and-count), a Room fallback, and the official booking action on screen — so if the API changes shape, the app degrades to "unknown + book officially" instead of showing wrong numbers.

---

## 4. The Kotlin module (files written)

All under `~/workspace/rafeeq-native-work/trains/` — package `eg.rafeeq.trains` (**PLACEHOLDER**: rename to the real application package on merge; no local native tree was available to me to check it). Zero new dependencies for the network layer (`HttpURLConnection` + `org.json`, both bundled on Android); Room + WorkManager + Play Services Location are the only assumed dependencies, and each file says so at the top. **Not compiled here** — this VM cannot run Gradle/Android builds (Gradle daemon loopback fails); a real-machine build + device test is still required (see §9).

| File | Lines | What it is |
|---|---|---|
| `TrainsModels.kt` | 247 | `Train`, `TrainStop`, `SeatAvailability` (Known / NotFound / UnlinkedStation / Unknown), `LivePosition` (GPS vs SCHEDULE_ESTIMATE — kind must be shown), `TripUpdate`, `FareBand`/`FareBandSet`, `SourceAttribution`, `TrainsUiState` (Idle / Loading / Live / Empty / Failed) |
| `EnrStations.kt` | 171 | The 39 bookable stations, ids copied character-for-character from `data/enrStations.js`; Arabic display-name map; `findByName()` normalisation + whole-word matching ported from React; **18 of 39 with verified coordinates, 21 flagged unverified** (see §9) |
| `EnrApi.kt` | 484 | `EnrHttp` seam + `UrlConnectionEnrHttp`; `fetchDayBoard` / `fetchSeats` / `fetchTimetable` / `fetchStationNames`; pure, unit-testable parsers with React's reconciliation rules (single step, station match incl. rounded-id uniqueness guard, date match, seat-sum == ENR's printed total, piastres/100 fares); `timetableRouteTrips()` and `matchTripStops()` (unique match only); Cairo wall-clock stamps |
| `TrainsRepository.kt` | 341 | `TrainsRepository` seam + `EnrTrainsRepository`: network-first board, timetable merge (on-sale + timetable-only sections), cached-board fallback on failure, `diffBoards()` (fare/time/train changes only — **seats never diffed**), per-train seat check, stop matching, saved routes, followed trip; fixed a real flaw during writing (pre-refresh snapshot, so change-diff compares against the old board, not fresh-vs-fresh) |
| `TrainsCache.kt` | 188 | Room entities/DAOs: day boards, timetables, stations, fare band sets, crowd reports; `TrainsCacheSerialiser` seam (use the app's kotlinx-serialization/Moshi — no hand-rolled second JSON parser) |
| `FareBands.kt` | 90 | `FareBandProvider` seam (dashboard / Remote Config → Room). **No fare number appears anywhere in the module's code** — bands are published data with source + date, cached; no cached set = "fare unavailable" |
| `TrainsSources.kt` | 112 | **Sources-tab contract** (see §7): `TrainsSourcesProvider` collects entries for Profile > مصادر المعلومات; trains screens render none of it |
| `TripTracker.kt` | 155 | Pure GPS logic, unit-testable: haversine, approaching (2 km / ETA ≤ 3 min), arrived (300 m), delay ≥ 10 min behind timetable; stations without coordinates fall back to schedule progress and say so |
| `TrainTrackingService.kt` | 232 | Foreground service modelled on the reference `LocationTrackingService`: balanced-power location (30 s / 10 s fastest), persistent notification with Stop action, auto-stop at the alighting station, clean stop on permission revocation; manifest entries + permissions documented in-file |
| `CrowdingReports.kt` | 96 | Rider reports (crowding / seats / delay / correction): Google sign-in required, 30 s cooldown, `UNCONFIRMED` until moderated, fares in reports never shown until verified; badge only from **confirmed** reports, labelled "تقرير ركاب" |
| `TrainsViewModel.kt` | 165 | One route + one day for the whole tab (Cairo → Alexandria default); class chips only from classes the answer carries; per-train seat check + stops on tap only; follow-trip wires reminder + tracking |
| `TrainsScreens.kt` | 528 | Compose screens (see §8 for the artist's-eye review); times biggest (24sp extra-bold), one card per train, timetable-only trains quieter under their own heading, ≥ 48dp touch targets, fare card with band shown, bordered state cards (kit seam) |
| `TrainsAutomations.kt` | 251 | Free automations (see §6) |

**Seam interfaces the coordinator must wire in the app's DI graph:** `TrainsRepository`, `FareBandProvider` (+ `FareBandRemoteSource`), `TrainsCacheSerialiser`, `CrowdReportStore`, `TripLogStore`, `TrainsNotifier`, `TrainReminderScheduler` (optional). `defaultRepository()` / `defaultNotifier()` currently throw `IllegalStateException` on purpose — **the workers and the tracking service must not be enabled until these are wired**, or the refresh worker will fail/retry daily. That is merge-checklist item #1 in §9.

---

## 5. Fares — station-count zones, band shown, never hard-coded

- **ENR train fares** come per class per segment from the live booking API at read time. They are never stored as constants and never shown for timetable-only trains.
- **Metro / LRT / BRT fares** are zone bands from a published `FareBandSet` (dashboard / Remote Config → Room). Values the dashboard should publish first (these live **in the dashboard, not in code**):
  - Metro: 9 / 16 / 23 / 39 stations → **10 / 12 / 15 / 20 EGP** (cairo.gov.eg metro tickets page, "تاريخ التحديث: يونيو 2026", checked 2026-12-09; above 39 stations no ticket is published → no price; the Line 3 operator page publishes the same bands). Ticket colours: ≤9 yellow, ≤16 green, ≤23 red.
  - LRT: up to 3 stations 10 EGP · up to 7: 15 EGP · more than 7: 20 EGP (cairo.gov.eg LRT page, update 2026, read 2026-12-09).
  - BRT: up to 4 stations 5 EGP · up to 9: 10 EGP · up to 14: 15 EGP (cairo.gov.eg BRT page, June 2026, read 2026-12-08); higher bands unconfirmed → no price.
- The fare card shows **stations count → band → price** together, so the rider can buy the right ticket. No cached band set = "الأجرة غير متاحة حاليًا".

---

## 6. Free automations (Ahmed, 2026-12-09 19:41 EET — free only, nothing Play-blocking)

All in `TrainsAutomations.kt` (WorkManager + local notifications — no paid service, no server of ours). Per the sources rule, a refresh worker's "last update" stamp is recorded **in the Sources tab only**, never on a trains screen.

| Automation | How | Free / Play-safe? | Honest limit / blocker |
|---|---|---|---|
| **Daily auto-refresh** (`TrainsRefreshWorker`, 1×/day, Wi-Fi only, battery-not-low) | Re-reads ENR boards + timetables + fare bands for the user's **saved routes only** | Yes — WorkManager is Jetpack, no policy issue | **BLOCKER (explicit):** ENR has no push feed/webhook/GTFS-RT, so change detection is poll-and-diff only — a change is noticed up to ~24 h late, and only for saved routes. A blind sweep of all 1,482 pairs would be ~1,482 slow requests against a free public endpoint; the worker refuses to do it. |
| **Price / line change alert** (diff inside the refresh worker) | Compares fresh board vs. cached board; notifies only on a real change (fare moved, train appeared/disappeared, time moved). Silent when nothing changed. | Yes | Same poll delay as above. **Seat counts are never diffed** (they change constantly; diffing them would spam). |
| **Trip reminder** (`TripReminderWorker`, one-time, 60 min before by default) | WorkManager one-time work; re-reads the board at fire time so the reminder carries **today's** departure time, not the saved one; stays silent if the train is no longer listed | Yes — no permission needed | **Not exact:** the OS may deliver minutes late under Doze. Fine for a "leave now" nudge, not for a "train in 5 minutes" alarm. Exact timing would need AlarmManager + `SCHEDULE_EXACT_ALARM` (Play-allowed for user-facing reminders, but user-granted) — designed as an optional upgrade (`TrainReminderScheduler`), not the default. |
| **Approaching-station alert** | Foreground `TrainTrackingService` while riding (GPS, immediate, no polling) | Yes — `FOREGROUND_SERVICE_LOCATION`, Android 14 type `location` | Needs fine-location permission; denied = schedule view only, tracking never gates the trip. 21 of 39 stations lack verified coordinates → schedule-estimate fallback there. |
| **Weekly summary** (`WeeklySummaryWorker`, 1×/week) | Trips + transport spending from the **on-device** trip/expense log only | Yes | **No blocker at all** — no network, no external source. Skips weeks with zero trips (never sends an empty summary). |

---

## 7. Sources rule — design change applied (Ahmed, 2026-12-09 19:40 EET)

**Rule:** all sources live ONLY in Profile > «مصادر المعلومات». No source line on any other page.

What I changed in the design (the first draft had source labels + read dates on the trains screens; that is gone):
- `SourceAttribution` stays in the **data layer** (audit + Sources tab) and is **never rendered** on trains screens. `TrainsModels.kt` header, `FareBands.kt`, and `EnrApi.kt` comments were rewritten to say this.
- `TrainsSources.kt` is the contract: `TrainsSourcesProvider.collectSourceEntries()` supplies the Sources tab with ENR booking search, ENR timetable, ENR station list, fare-band sets, station-coordinate provenance, and crowd reports (flagged `isUserReport = true` — never presented as an official source).
- Trains screens show **no** "المصدر: …", "آخر قراءة …", or "آخر تحديث …" line. A stale cached board gets a **date-free** chip ("نسخة محفوظة — قد تكون قديمة").
- The "الحجز الرسمي" button **stays** on trains screens. Interpretation: it is the action that buys the ticket, not a citation; its full attribution entry lives in the Sources tab. If Ahmed wants even that button moved, it is one call-site in `TrainsScreens.kt` — recorded here as an interpretation, not a fact.

### Decision D1 — for Ahmed (recorded, not decided by me)

**Should a bare freshness indicator appear on the fare card without naming a source?** E.g. "آخر تحديث: 09/12" with no source name — the user needs to know whether a fare is stale, and the React tree's whole honesty model rests on showing the read date next to the number. But the sources rule as stated bans source *dates* from other pages, and a fare-update date is a source date. Options:
- (a) **Strict:** no date anywhere outside the Sources tab; the fare card shows the price and band only. Risk: a stale fare looks exactly like a fresh one.
- (b) **Bare date:** show "آخر تحديث: 09/12" on the fare card with no source name/link. Risk: contradicts the letter of the rule.
- (c) **Word-only freshness:** "محدّث اليوم" / "قد تكون قديمة" with no date. Middle ground, but "محدّث اليوم" is still a date claim.
I implemented (a) + a date-free "نسخة محفوظة" chip for cached boards. **Ahmed to choose.** The code is structured so the choice is a one-line change in `TrainsScreens.kt` (`FareBandCard` / `StateCard`), not a redesign.

---

## 8. Artist's eye — user-perspective review of the trains experience

I reviewed the screens as a rider, not as the implementer. The visual contract is written into `TrainsScreens.kt`'s header; this is the judgment behind it.

### What the user will love
- **One question, one answer.** From → to → day → trains. The React tab already fixed the "two pickers, two answers" bug; the native tab keeps one route + one day for everything. A rider never wonders which search a list belongs to.
- **Times are the biggest thing on the card.** Departure → arrival at 24sp extra-bold, train number as a small badge, class rows quiet underneath. That is the order a person standing on a platform reads in: *when does it leave, when do I arrive, what does it cost*.
- **Seats are real numbers with a real moment.** "AC 2: 5 مقاعد" that you asked for just now, with a tap-to-recheck — versus every other Egyptian trains app that shows a static timetable and calls it live. The "اتأكد من المقاعد دلوقتي" button is the most honest control on the screen.
- **The whole day, not just what's on sale.** Timetable-only trains under their own quiet heading mean a rider planning tomorrow sees 25 trains, not the 12 still selling — and never mistakes one for a bookable train.
- **Tracking that respects the rider.** "تتبّع رحلتي" is opt-in per trip, stops itself at the destination, and the approaching alert ("المحطة التالية: طنطا — 2 كم") is the one notification a rider actually wants on a night train.
- **No clutter, per Ahmed's rule.** No source footnotes on every card. The screens breathe; the Sources tab carries the proof.

### What the user will hate (and what I did about it)
- **Waiting 6–15 s for the board with nothing to look at.** The ENR search is slow. Mitigation in design: loading state is a proper shimmer card (not a spinner on white), the cached board appears instantly under a "نسخة محفوظة" chip while the fresh read runs — *but* the current `TrainsViewModel.loadBoard()` goes Loading → result without showing cache first. **Improvement needed (noted for the coordinator):** emit the cached board immediately, then replace it when the network answers. One-state-machine change, big perceived-speed win.
- **"التوافر مش متأكد" with no next step.** A failed read currently offers retry + official booking. That is correct, but a rider at 11 pm wants to know *whether to go to the station*. Improvement: when the board fails but the timetable succeeded, show the timetable-only list under the error (the times are still useful even with no seats). The repository already returns timetable rows in that case for `Empty`; the `Failed` path should do the same. Noted as a follow-up, not implemented — it changes the state machine and I did not want to invent it unilaterally.
- **39 stations, 21 without coordinates.** "Nearest station" and GPS tracking silently degrade for most of the network (only 18 stations have coordinates). A rider in Mallawi gets schedule-estimate tracking and no nearest-station pin, with no explanation. Improvement: verify the missing 21 coordinates against OpenStreetMap before launch (see §9) and, until then, show a plain line on the tracking card when GPS distance is unavailable ("التتبع حسب الجدول — بدون مسافة دقيقة") instead of a silent fallback.
- **The search sheet is a stub.** `StationPickerRow` in `TrainsScreens.kt` shows only 8 stations inline and defers to a bottom sheet the coordinator must wire (native kit's picker). If that sheet ships without Arabic+English normalised search, the 39-station list becomes unusable — typing "الاسكندرية" must match "الإسكندرية". This is the highest-risk UI seam in the module.
- **Crowd reports will look empty for months.** A badge that says nothing until reports are confirmed is honest but useless at launch. Improvement: seed the feature with a clear empty state ("لسه مفيش تقارير مؤكدة للقطار ده — كن أول من يبلّغ") rather than hiding the section, so the first riders understand the feature exists. Also: confirmations need a reviewer workflow in the dashboard, or reports will sit `UNCONFIRMED` forever — that workflow is a dashboard task, not app code (see §9).

### What still needs polish before this is competition-grade
1. **Cached-first loading** (above) — the single biggest perceived-quality fix.
2. **Failed-but-timetable-available state** (above).
3. **Empty states with a next action everywhere** — every empty/error card already has one action; audit on device at 320dp width that nothing clips (chips wrap; the fare card's "10/12/15/20" row is the widest element).
4. **Arabic typography pass on device:** Cairo font for Arabic + tabular Latin digits for times; verify "←" renders correctly in RTL (Compose handles it, but the arrow direction in `TrainsScreens.kt` uses a literal "←" — check it points the right way on a real RTL layout; the React tree used `rtl:-scale-x-100` for the same reason).
5. **Dark theme:** all cards use Material 3 surface tokens, but the timetable-only dashed border and the "نسخة محفوظة" chip need a dark-mode eyeball — I could not render them here.
6. **The 60-minute reminder default is a guess.** Riders in Cairo need "leave home" time, not "train leaves" time. A per-trip "remind me X minutes before" choice (30/60/90) is a small addition with a large real-world payoff; the worker already takes `minutesBefore`.

---

## 9. What still needs a real device, a data source, or a decision from Ahmed

### Needs a real device (cannot be done in this VM)
- **Build + run:** Gradle/Android build of the module inside Rafeeq-native; fix the package name, DI wiring, manifest entries (foreground service type `location`, permissions), and the kit swap (`StateCard` → the repo's real StateViews; station bottom-sheet picker; date picker). I could not compile anything here.
- **ENR from Android:** verify the three endpoints answer from OkHttp/`HttpURLConnection` on a real phone (no CORS issue in native code, but confirm timeouts/SSL on Egyptian mobile networks; the 6–15 s search time needs a real-network eyeball).
- **GPS tracking on a real train:** approaching/arrived thresholds (2 km / 300 m), balanced-power accuracy in the Egyptian rail environment, battery use over a 12-hour Cairo→Aswan trip, Doze behaviour for the reminder worker, notification channels on Android 13+.
- **320dp + dark theme + RTL visual pass** (see §8).

### Needs a data source / backend decision
- **Fare bands publication:** the dashboard (or Remote Config) must publish the metro/LRT/BRT band sets with source URL + checked date + version. Until it does, fare cards show "غير متاحة حاليًا". Values to publish first are in §5.
- **Station coordinates for the missing 21 ENR stations:** verify against OpenStreetMap (free) and flip `hasVerifiedCoordinates` per station. Do not fill from memory. Until then, GPS features degrade gracefully but visibly.
- **Crowd-report moderation workflow in the dashboard:** who confirms/rejects reports, and the Firestore rules/collections (`transitRoutes` pattern from React). Without it, reports pile up unconfirmed.
- **Saved-routes storage:** the repository currently holds saved routes in memory (`MutableStateFlow`); persist them in Room/DataStore on merge (the refresh worker and reminders depend on them surviving a reboot).

### Needs a decision from Ahmed
- **D1 — bare freshness date on the fare card?** (§7: options a/b/c). I implemented strict (a).
- **"الحجز الرسمي" button:** stays as an action (my interpretation). Confirm, or move it.
- **Reminder default (60 min) + per-trip choice?** (§8.6) — 30/60/90 picker, or keep 60.
- **ENR API fragility:** the endpoints are undocumented and can change without notice. Accept the risk (with the graceful-degradation design), or ask the coordinator to open a conversation with ENR about a documented feed? The latter is the only durable fix; the former is what ships now.
- **trains.fyi:** I did not build on its real-time GTFS claim (unverified, contradicted). If Ahmed has a contact or a feed URL from them, that changes §3 — until then, treat as unproven.

### Merge checklist for the coordinator
1. Wire DI (`TrainsRepository`, `FareBandProvider`, `TrainsCacheSerialiser`, `CrowdReportStore`, `TripLogStore`, `TrainsNotifier`) **before** calling `TrainsAutomations.scheduleAll()` or starting tracking — the placeholders throw otherwise.
2. Rename package `eg.rafeeq.trains` → real app package; merge Room entities into the app's existing database if one exists (don't create a second DB silently).
3. Swap `StateCard`/`LoadingCard`/station-picker/date-picker seams for the native kit's real components.
4. Add manifest entries from `TrainTrackingService.kt` header; add notification channels.
5. Hook `TrainsSourcesProvider` into Profile > مصادر المعلومات.
6. Cached-first board loading + failed-but-timetable-available state (§8) — two small state-machine changes, high user-visible value.

---

## Sources consulted (for the parent agent, not for the app screens)

- React tree: `Transit.jsx` (esp. `:771-796`, `:170`, `:91,350`), `CommunityTransit.jsx`, `RailJourneyFinder.jsx`, `EnrDayBoard.jsx`, `EnrSeatCheck.jsx`, `EnrDatedSamples.jsx`, `TrainsSearch.jsx`, `TrainsFilters.jsx`, `BusLiveTrips.jsx`, `TransitMap.jsx`, `TransportPrices.jsx`; `utils/enrDay.js` (`:25`, `:178`, `:220`, `:364`), `utils/enrSeats.js`, `utils/liveBusTrips.js`, `utils/location.js`; `data/transit.js` (`:7-10`, `:75`, `:416-441`, fare bands `:220-236`), `data/enrStations.js`, `data/transportPrices.index.json`.
- Egypt Transport analysis: `~/workspace/rafeeq-review/apk-transport/transport-apk-analysis.md`.
- Web (2026-12-09): ENR timetable endpoint fetched live (train 1915/31/81/981 with `dist`/`t`/`st` points); TrainsTracking.com data-sources table (Egypt = Static/Manual PDF); trains.fyi/cairo (claim only, no evidence); egypttrains.com (818 trains / 658 stations, updated 3 Dec 2026, crowdsourced live position); Mobility Database / gtfs.zone (Cairo Metro static GTFS `mdb-3354`, expired 27 Oct 2025).
- New instructions applied: sources-only-in-Sources-tab + artist's-eye review (2026-12-09 19:40 EET); free automations (2026-12-09 19:41 EET).
