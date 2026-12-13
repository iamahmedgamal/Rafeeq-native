# Lane A (worship) + Lane E (vault/money) delivery - round 1

Contents
- `app/src/main/java/eg/rafeeq/app/worship/` - lane A pure logic (7 files)
- `app/src/main/java/eg/rafeeq/app/expenses/` - lane E money logic (5 files; `ExpensesLog` is the port,
  the foundation's `ExpensesStore.kt` is left untouched)
- `app/src/main/java/eg/rafeeq/app/lanes/{WorshipLane,ExpensesLane}.kt` - entry files plus the
  `KvWorship` / `KvExpenses` adapters from `KeyValueStore` to the lane's minimal store interface
- `native/parity/` - the JS-vs-Kotlin comparison harness (node + kotlinc, no Gradle, no Android SDK)
- `docs/lane-a-worship-checklist.md`, `docs/lane-e-vault-money-checklist.md`

Run the comparison (from this project root; needs node and kotlinc):
    sh native/parity/run-worship-parity.sh      # 1511 cases
    sh native/parity/run-expenses-parity.sh     # 127 cases

Each script runs the legacy JS over a fixed case list, compiles the Kotlin port with kotlinc, runs it
over the same inputs and diffs the two result maps case by case; any difference exits non-zero.
The legacy modules under test are vendored in `native/parity/legacy/src/utils/` so the harness runs
without the full legacy repo. Set `RAFEEQ_LEGACY_ROOT` to a legacy checkout to compare against the
live source instead.

No Android or Compose imports in any file above, so they compile on a plain JDK. The lane entry
bodies are still `StubScreen`: screens are next, and I am not claiming any screen closed.
