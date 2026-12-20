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
