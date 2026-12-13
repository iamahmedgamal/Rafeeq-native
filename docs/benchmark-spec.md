# Benchmark: the Schools screen (lane F)

Two teams build the same screen from this file. It is the only brief either side gets. Nothing here may be interpreted loosely: every state, string and gate below is graded as written, and a state that is missing counts as failed even if the others are perfect.

Legacy source of truth: `components/Schools.jsx` (476 lines) in the 2.10.53 repo. This document pins what that screen does; where this file and the legacy disagree on wording, this file wins, because both sides are graded against this file.

## What is being built

The Schools directory: a searchable, filterable list of schools in Egypt, fed from the backend and cached on the device, with a per-school card that can fetch its full record, plus an application wizard with document checklists. It is visible in the Play build (not behind the health flag), and it must not depend on camera, barcode, GPS or biometrics for its core states.

## Strings

These are the UI strings, verbatim. Counting forms are separate words in Arabic: 1 = `مدرسة`, 2 = `مدرستين`, 3-10 = `مدارس`, 11+ = `مدرسة`.

| Where | String |
| --- | --- |
| Screen title | `دليل المدارس · رفيق` |
| List heading, no count | `دليل المدارس` |
| List heading, with count | `دليل المدارس (N)` where N is the filtered row count |
| Any-filter reset chip | `الكل` |
| Type filters | `مدارس خاصة لغات` (stored label `لغات / خاص`), `إنترناشونال (أمريكي/بريطاني)` (stored label `إنترناشونال`), `مدارس التكنولوجيا التطبيقية` (stored label `التكنولوجيا التطبيقية`) |
| Region filters | `القاهرة`, `الجيزة و6 أكتوبر`, `الإسكندرية`, `الدلتا والقناة`, `الصعيد`, `سيناء والبحر الأحمر`, `مطروح والوادي الجديد`, `أخرى` |
| Stage filters | `الحضانة`, `التمهيدي`, `الابتدائي`, `الإعدادي`, `الثانوي` |
| Card: address line | `العنوان: <address>` |
| Card: fees line | `مصروفات استرشادية: <fees> · راجع المدرسة` |
| Card: phone line | `التليفون: <phone>` |
| Card section label | `بيانات المدرسة المتاحة` |
| Card fetch failure | `بطاقة المدرسة ما اتجهزتش. جرّب تاني.` |
| Paging, more rows | `فيه سجلات تانية، حمّل الدفعة التالية عشان تدخل في البحث.` |
| Paging, end of list | `وصلنا لنهاية القراءة دي، والتحديث يبدأ من الأول.` |
| Appending a page | `جاري تحميل الإضافات…` |
| Wizard sections | `أقسام المدارس`, `خطوات التقديم`, `بوابات التقديم` |
| Sync stamp | `· آخر تحديث <time>` |

A school row's subtitle is `<type> · <area>` joined with a middle dot and a space, omitting either part when it is empty.

## States, each of which must exist and be reachable

1. **Directory, first load.** Heading without a count, a loading state in the list area, no filters applied.
2. **Directory, ready.** Counted heading, all filter families visible with `الكل` selected, the first page of 25 rows, each row showing name and subtitle.
3. **Filtered, results.** Every filter change re-filters the full loaded set and resets paging to the first 25 rows. Region, stage, type and search combine with AND. Search matches name, area and address, case-insensitively for Latin text.
4. **Filtered, no results.** An explicit empty state for "filters match nothing". This is a different message from the next state, and both must exist.
5. **Source empty.** The backend returned no rows at all. Distinct copy from the no-results state.
6. **Source error, first load.** An error state with a retry that re-requests; retry must be idempotent.
7. **Appending a page.** `جاري تحميل الإضافات…` while the next batch loads, with the already-visible rows still on screen and still scrollable.
8. **Append failed.** The append error must leave the existing rows intact and offer retry. Losing loaded rows on a failed append is a failure.
9. **Paging footer, more.** `فيه سجلات تانية، حمّل الدفعة التالية عشان تدخل في البحث.` plus the remaining count.
10. **Paging footer, end.** `وصلنا لنهاية القراءة دي، والتحديث يبدأ من الأول.`
11. **Offline with cache.** Rows from the local cache are shown, the sync stamp `· آخر تحديث <time>` is visible, and anything that needs the network is disabled rather than failing on tap.
12. **Offline without cache.** An explicit state, not a blank list.
13. **Card fetch, busy.** Opening a school's card shows a busy state on that card only; the list stays interactive.
14. **Card fetch, error.** `بطاقة المدرسة ما اتجهزتش. جرّب تاني.` with retry.
15. **Card, loaded.** Name, subtitle, then whichever of the address, fees and phone lines exist, under `بيانات المدرسة المتاحة`. A missing field is omitted, not shown empty.
16. **Wizard.** `أقسام المدارس`, `خطوات التقديم`, `بوابات التقديم`, with flow selection and a document checklist whose checked state persists while the screen is open.
17. **Nearest school, permission denied.** An explicit message, no crash, no silent no-op.
18. **Nearest school, busy.** Busy state on the control that triggered it.
19. **Nearest school, result.** The nearest row is marked, with the distance.

Every state above is required in light and dark, at 411dp and at 320dp, right-to-left.

## Interactions

- Changing any filter resets paging to the first 25 rows and keeps the search text.
- The count in the heading reflects the filtered set, not the loaded set.
- The next-page action appends; it never replaces, and it never clears the search text.
- Opening a card fetches only that school's full record; it must not reload the list.
- Retry on any failure re-runs only the failed request.
- The cached list is written whenever a full sync succeeds, under the legacy key `rfq_schools_sync_cache_v1`, in a shape this side reads back without migration.

## Data contract

Rows come from the backend directory endpoint with, per school: id, name, type, area, address, fees, phone, stage, region. The card fetch returns the same row plus any extra record fields. Both sides must work against a fake implementation for tests and renders; no test may hit the network.

## Gates, identical for both sides

1. Compiles, and `:app:testDebugUnitTest` passes.
2. The filter, sort, paging and cache logic is proven against the legacy JavaScript: the same inputs through the legacy function in node and through the port, with the cases committed as a JSON fixture.
3. Every state in the list above rendered: light and dark, 411dp and 320dp, inspected at 3x zoom.
4. Source-string diff against the table in this file comes out empty.
5. Sample data only in test sources; the shipped screen starts empty and offline-safe.
6. No camera, barcode, GPS or biometric dependency for any state except the nearest-school block, which must degrade as states 17-19 describe.
7. Nothing outside the screen's own package is edited.

## Deliverable

Both sides submit the same way: patches or a pull request against `main` at the commit named in the handoff. The faster side wins on the first submission that passes every gate above; a submission that fails a gate does not count as faster, it counts as unfinished.

## Canonical wording for two states the legacy had no copy for

Neither the spec table nor the legacy screen carried copy for these two states, so the wording below is canonical for both sides. Copy it byte for byte from here, or from `SchoolsCopy.kt` in the lane F package, which is the same bytes.

**State 5, source loaded but the directory came back empty** (`SchoolsCopy.SOURCE_READY`):

> اتحمّلت بيانات الدليل المتاحة. ده مش تحقق رسمي جديد من كل مدرسة أو مصروفاتها.

**State 12, offline with no cache to fall back on** (`SchoolsCopy.SOURCE_FAILED`), with the legacy sync-incomplete line as its hint (`SchoolsCopy.SOURCE_FAILED_HINT`):

> مدارس egyptschools.info ما اتحمّلتش.

> تحديث دليل المدارس ما اكتملش. المعروض من الدليل الأساسي وآخر بيانات اتحملت، وممكن ما يشملش أحدث التعديلات. ده مش تأكيد إن مفيش مدارس أو تعديلات.
