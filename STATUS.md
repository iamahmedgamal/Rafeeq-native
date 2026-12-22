# Finish 2026-12-21 — Android
Base `22d45289` (main); incremental review branch only; no signing, release, or remote build.

| Item | Status / evidence |
|---|---|
| USD pricing | Code pushed: independent six-field pricing reader, amount/currency summary, five-minute cache, two tests. Blocked: actual device read and purchase review not run. |
| Unified travel | Code pushed: dated ENR + bus results, separate recorded routes, city-to-station expansion, SuperJet own live source, 120s seat-age rule, explicit unavailable duration/fare/count and operator booking link. Blocked: live provider/device verification, complete nationwide operator and multimodal coverage, White Bus live route IDs, and actual runtime screenshots. No additional unsourced operator introduced. |
| Metro | Code pushed: published METRO_FARES and line 1/2 hours wired; line 3 not invented; existing offline fallback retained; tests added. Blocked: Android test and screen render. |
| Filler and layout | Code pushed: assistant guest history promise removed, community/profile/source filler removed, vault title measurement/stacking rather than clipping, service reminder within card and RTL chevrons. Blocked: remaining 20-screen sweep completion and 320/360 device evidence; no before/after images fabricated. |
| Native English | Existing scanner and fixture tests ported without blanket merging. Blocked: runtime 266 dynamic expressions screen-by-screen, scanner and full unit suite execution. |
| Update channel | Code pushed: allowlisted release notes attached only to exact manifest version/build/hash/URL, locale selected, tests added. Blocked: older handset cannot receive anything until a signed newer release is published in Rafeeq-eg; post-install once-per-build dialog not implemented. |
| Instant saves | Goals already writes the local store from action callbacks; native SharedPreferences remains asynchronous and SyncEngine has a five-second cloud debounce. Blocked: safe durability/sync refactor, appointments/settings/vault and kill-process test; changing all storage writes to synchronous would risk main-thread stalls. |
| Vault | Existing account recovery retained; not tested on device this round. |
| AppContent | Blocked: actual reader-to-editor coverage and roundtrip against isolated data not completed. |
| Premium | App identity/FAB preserved; targeted layout/filler fixes above. Blocked: full native interaction, motion, widgets and visual proof. |
| Build/test | Added Kotlin tests but did not execute Android build/screenshot suites; base owner's green run does not prove this branch. |
| Main | No changes to main; merge remains with owner. |

Companion branch: `iamahmedgamal/Rafeeq:finish-2026-12-21`. All delivered code is on GitHub; no need for a stale replacement ZIP.

- English follow-up: restored previously reviewed dictionary keys and routed raw goal, inbox, emergency, share-card and SuperJet UI text through existing dictionaries. Targeted literal-key comparison passed; complete scanner and device dynamic-expression verification pending.

- Sync safety: an edit no longer cancels an already-claimed upload batch. Timer generations reject stale claims and a mutex serializes queued/full passes. Added regression test with a suspended upload and second edit; Android execution pending. Local instant durable persistence is still not verified; cloud coalescing retained to avoid excess reads/writes.


## Final-round correction — native appContent (21 Dec 2026)

| Scope | Status |
|---|---|
| Registry/manifest/document installation | Implemented: appContent registered as a document pack, validated before an atomic pointer flip, installed changes observed by Compose; one initial refresh on upgraded installations. Existing refresh cadence otherwise unchanged. |
| Six kinds | Implemented: variants, variantLogistics, schoolFlow, schoolDocument, emergencyNumbers, metroSubscription. All use the installed document over the existing base records; absent fields stay intact. Published unverified fees cannot fall back to an unrelated base fee. Emergency dialing identity stays immutable. |
| Dashboard-to-app proof | Blocked: no Android SDK/emulator or local Gradle available; no production write permitted. Added reader regression tests; static school identity parity verified for all 15 base documents. CI build-check enabled on this branch; results pending. No simulated screenshots. |
| Remaining appContent types | Blocked by explicitly narrowed six-type scope: schoolGuide (no matching native reader), schoolDocumentCreate, visaCreate and subsequent visa kinds, metroLine/metroStation, all other kinds; no new data or screens. |
| 38 × 128 editor audit | Paused per correction until the native reader is proven on device. |
| English | Native static gate passed: 2777 lookup sites, zero missing/raw/review; 265 dynamic expressions remain unverified at runtime. |
| Remaining filler, website, dashboard redesign, persistence kill tests, vault, release and post-install dialog | Paused per correction; no claims of completion. |
| Main, release, signing, Google config, transport/product/school dataset files | Untouched. |


## 22 Dec release closure — incremental review branch
- Scanner: QR text results now leave camera composition; Scan again starts a fresh camera session. Disposal rejects late provider callbacks, unbinds only owned use cases, closes every frame in finally, and exposes manual entry after denial. Decoder serializes reuse, accepts last-pixel-sized Y buffers, rejects truncated buffers, and preserves non-GTIN QR links/text. Added decoder and payload tests; device camera and Kotlin execution still unverified.
- School portals: published corrections now resolve the same stable FNV identity as the dashboard, retain base rows/order, restrict replacement URLs to HTTPS government/existing hosts, and show the source. Added reader tests. This adds one reader only; all remaining AppContent kinds and isolated publication-to-device proof are still open.
- No release, signing, production writes or builds performed. Companion dashboard PR #96. Remaining full visual, accessibility, runtime, security and release checklist is not certified.
