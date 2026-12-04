# Working on Rafeeq native

Native Android rebuild of Rafeeq (Kotlin + Compose), package `eg.rafeeq.app`, Arabic-first and RTL, dark theme as the default. Local only: no WebView, no live Firestore reads, no backend calls in tests.

The legacy app (2.10.53, Capacitor + React) is the spec. Where this repo and a Play build screenshot disagree, this repo wins unless the owner has said otherwise since.

## Build and test

```
gradle --offline :app:testDebugUnitTest          # unit tests
gradle --offline :app:recordPaparazziDebug       # render the Paparazzi snapshots
```

Both must be green before a change goes in. Nothing is uploaded from here; there is no CI.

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
