# Working on Rafeeq native

Native Android rebuild of Rafeeq (Kotlin + Compose), package `eg.rafeeq.app`, Arabic-first and RTL, dark theme as the default. Local only: no WebView, no live Firestore reads, no backend calls in tests.

The legacy app (2.10.53, Capacitor + React) is the spec. Where this repo and a Play build screenshot disagree, this repo wins unless the owner has said otherwise since.

## Build and test

```
gradle --offline :app:testDebugUnitTest          # unit tests
gradle --offline :app:recordPaparazziDebug       # render the Paparazzi snapshots
```

Both must be green before a change goes in. Nothing is uploaded from here; there is no CI.

### Two traps that cost an afternoon each

**Stale Kotlin incremental state after a merge.** Every branch shares `app/build`. After merging a branch, the
compiler can report `Unresolved reference` for symbols that exist (`parity.resourceText`, `SchoolsStateGallery`),
because the incremental cache still describes the other branch. Nothing is wrong with the code. Clear
`app/build/kotlin` and `app/build/tmp/kotlin-classes` and rebuild before believing any such error.

**Paparazzi has no Activity.** A screen that registers an activity result (the family labs photo picker) throws
`No ActivityResultRegistryOwner was provided` before drawing a pixel. That is the harness, not the screen. Wrap the
content in `WithActivityResults { }` (test sources) which supplies a registry that accepts a launch and never
answers, and the frame records normally.

**A fixture can invent a defect.** A shot test that passes its own values can produce a frame that looks like a
product bug: `socials = listOf("فيسبوك" to "x")` drew bare text chips where the real card is `SocialLinksSection` with
four icon tiles, and the empty box was reported as a missing asset. Before a frame becomes a defect report, check
what the real composable renders and whether the fixture is standing in for it.

**Also:** a Paparazzi frame over 1000px is downsized, so frame at 960x1000 and scroll. Popups (DropdownMenu) cannot
be drawn at all, so a tap-only state needs an inline design or a seam.

## Who owns what

| Area | Owner |
| --- | --- |
| Foundation, Home, shell and tab host, tutorial, final integration | integration owner (this repo's main) |
| Lane A: worship (prayer times, adhan, Quran, radio, khatma, azkar, qibla, tasbeeh, fasting) | lane A agent |
| Lane B: community (feed, posts, badges, ranks, avatars, report) | lane B agent |
| Lane C: transit (metro, trains, buses, prices, places) | lane C agent |
| Lane E: vault and money (vault, expenses, budget panel, goals, notification health) | lane E agent |
| Lane H: account, Pro, Ask Rafeeq (sign-in, profile, subscription, billing, rewards, settings) | integration owner, partly built: coordinate before starting |

## Lanes an outside contributor can take without conflicting

These have no owner and no code beyond route stubs:

- **D: family and health** (about 7 screens). Family, FamilyHousehold, InfantTracker, VitalsLog, LifeTimeline, VaccineEvidence, EmergencyCard. Hidden in the Play build; the code is guarded, not deleted.
- **F: products and places of record** (about 7). ProductsDirectory, ProductSheet, barcode scanner, PublicProductHistory, BrandReference, Schools, OfficesDirectory, NearestOffice.
- **G: services, search and abroad** (about 9). GlobalSearch, the 224 service template pages, BillCalculator, OfficialSources, Abroad, VisaGuide, EmbassySelector, TransferTips, LocalGold and DailyGoldAlerts, HolidaysCard.

Lane H is listed above rather than here because the profile, Pro subscription card and rewards centre are already written. Ask before editing those files.

Each lane owns one package (`ui/<lane>` for screens, `<lane>/` for data) and its own resources prefixed `<lane>_`. Do not edit another lane's files, `Routes.kt`, the theme or the shared kit; ask the integration owner instead. That is how the lanes stay mergeable.

## How to submit

Send a patch or open a pull request against `main`. A change is accepted when:

1. It compiles and `:app:testDebugUnitTest` passes.
2. Logic is proven against the legacy JavaScript: the same inputs run through the legacy function in node and through the Kotlin port, with the cases checked in as a JSON fixture.
3. Renders are inspected: Paparazzi snapshots at 3x zoom in light **and** dark, plus a 320dp width wherever the legacy has a breakpoint there.
4. The strings match what the user sees: the source-string diff against the legacy component comes out empty, checked against the i18n overrides and remote labels, not the fallbacks.
5. No secrets, no keys, no keystores, no user photos. Sample data lives only in test sources; main code defaults to empty.
6. The package name, signing keys, app identity and Google services keys are untouched.

## Where the screens stand

Honest count: **1 of about 60 screens is closed.**

Closed: **Inbox** (the notifications tab). It passed all of the gates above: the checklist against `App.jsx` 909-927, a string diff of zero, the time-ago helper proven on 13 node cases plus a store round-trip, and light, dark and 320dp renders.

In progress, not closed: everything else. Home, profile, the Pro subscription card, the rewards centre, the expenses screen with its budget panel, goals, vault, community and transit have code and renders but have not passed every gate. Nothing device-side is verified: alarms, notifications, PDF share, sound preview, billing and sign-in all need a real device.

## Dot

Dot is an outside assistant (ChatGPT custom assistant) with read-only GitHub access to this repo, building screens separately. To avoid duplicate work:

- **Dot takes lane G**: paper services - the government service pages, fees and checklists, official sources, the bill calculator, and service detail with a local document checklist. None of it is written natively yet; `ServicesLane.kt` is an empty stub.
- **Dot stays off lane C (transit and metro).** It is already written and merged: `TransitScreen` plus `MetroTab` with the metro map and route summary, trains, buses, prices and nearby places, with light, dark and 320dp renders. A second metro route picker would collide with it.
- **Dot stays off lane H** (account, Pro, billing, rewards, settings) and off Home, the tab shell and onboarding, which the integration owner holds.
- **Patch only, against `main`.** Same gates as everyone else in "How to submit" above: compiles, `:app:testDebugUnitTest` passes, node-vs-Kotlin parity fixtures for logic, 3x light and dark renders plus 320dp, string diff zero, no secrets. Nothing is pushed by Dot; the integration owner merges.
