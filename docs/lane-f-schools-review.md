# Schools review: six findings, one fix each

Independent review of the Schools screen (spec 4195788). Each finding below names the defect, the fix, the
test that fails without the fix, and the mutation check that proves the test bites. Mutation = restore the old
behaviour in the fixed file, recompile that file against the green jar, run `parity.schools.SchoolsLoaderTest`.
Every mutation below failed the named test for the reason it names.

| # | Finding | Fix | Test | Mutation result |
|---|---------|-----|------|-----------------|
| a | `عرض المزيد` only raised a local limit; append refetched with no cursor and replaced the rows | `SchoolsLoader.appendPage`: shows rows already loaded with no request, otherwise sends `cursor = last loaded row id` and merges `distinctBy(id)`; a failure keeps the rows. `sourceHasMore` keeps the button alive after a full page | `theNextPageAsksForTheRowAfterTheLastOne`, `aFailedAppendKeepsTheRowsAlreadyOnScreen`, `showingRowsAlreadyLoadedAsksTheSourceForNothing` | `cursor = null` -> expected 30 rows, got 25. `appended(next)` instead of `appended(merged)` -> expected 30, got 5 |
| b | Card retry was bound to close; loading was a block-level spinner, not on the row | `onRetryCard` re-requests the same id through `SchoolsLoader.openCard`; state 13 shows the row's name above the spinner; failure touches only the card | `aCardRetryReasksOnlyThatRowAndLeavesTheList` | openCard success clears rows -> "the list must not move when a card retries expected:<3> but was:<0>" |
| c | Offline still fetched (directory and card); the offline retry went to the network | `SchoolsLoader.refresh`/`openCard` return before any call when `online()` is false; `retryFromCache` reads the store only | `anOfflineBuildNeverCallsTheSource`, `theOfflineRetryReadsTheCacheAndNeverTheNetwork` | offline guard removed from refresh -> directory calls 1. Guard removed from openCard -> card calls 1 |
| d | Type chips passed the display label while the filter compares the normalised key | `SchoolsLogic.typeChips` returns (key, label) pairs; the screen filters on the key and shows the label | `aTypeChipKeyIsWhatTheFilterCompares` | `typeChips` returns (label, label) -> "the chip key for مدارس خاصة لغات has to differ from its label" |
| e | Decoder ignored the single `stage` and `region` in the directory contract; a zero result hid the heading count | `SchoolsCache.toSchool` falls back to `region` for `gov` and to `stage` for `stages`; `headingCount` returns `filtered.size` whenever rows are loaded | `theCacheReadsTheSingleStageAndRegionForm`, `aFilterThatMatchesNothingStillCountsZero` | region fallback removed -> expected الجيزة, got "". stage fallback removed -> expected [الإعدادي], got []. count guard restored -> expected 0, got null |
| f | A successful sync with an empty list skipped the cache write | `refresh` always writes the cache, including an empty list | `anEmptySyncClearsTheCacheItReplaced` | write wrapped in `if (rows.isNotEmpty())` -> cache still held 2 rows |

## Behaviour change from legacy, deliberate

Legacy fetched one snapshot of at most 100 rows and paged it locally with `setVisibleCount(c => c + PAGE_SIZE)`
(Schools.jsx:21, 215, 400). This build asks the source for the next page when the rows it already holds are all
on screen, with the last loaded row's id as the cursor, and merges. The reason: the review's acceptance for (a)
is a real next-page request that keeps the 25 loaded rows on failure, which local paging cannot satisfy. Nothing
already loaded is ever dropped.

## Gate

`native/parity/run-junit-gate.sh`: 138 tests, expected 138, PASS. New in the compile list:
`schools/ui/SchoolsLoader.kt` and `storage/KeyValueStore.kt`.

## One file moved outside my lane

`storage/KeyValueStore.kt` held `PrefsStore`, which imports `android.content.Context`, so the plain-kotlinc gate
could not compile the file at all. `PrefsStore` now lives in `storage/PrefsStore.kt`, unchanged, same package.
No logic touched, no call site changed, nothing new depends on it. Reported so it is not a silent edit.
