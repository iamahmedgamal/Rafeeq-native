# Local data encryption (the seal)

Branch: `security/local-seal` · 19 Dec 2026

Until this branch only the vault was encrypted. Everything else the app kept on the phone was readable
text: expenses, goals, the assistant's saved conversations, the worship log, saved trips, product
reports, the vault's document list and its ids. Anyone who could read
`/data/data/eg.rafeeq.app` (root, a forensic image, a rooted backup tool) read the person's life without
ever needing the vault PIN.

Now every one of those is sealed with AES-256-GCM under a key the Android Keystore wraps and never
exports.

## What is sealed

| Where | What it holds | How |
| --- | --- | --- |
| `shared_prefs/rafeeq_local.xml` | expenses, goals, chats, worship log, trips, settings, vault lock (salt/verifier/attempts), notification prefs, every synced document | `PrefsStore` → `SealedKeyValueStore` |
| `shared_prefs/rafeeq_products.xml` | the product reports a person wrote, and the daily cap | `SealedPrefs` |
| `shared_prefs/rafeeq_widget.xml` | the prayer snapshot (place, times) and the card choice | `SealedPrefs` |
| `shared_prefs/rafeeq_daily_notifs.xml` | the armed daily (khatma) reminders | `SealedPrefs` |
| `shared_prefs/hijri_months.xml`, `datapacks.xml`, `mushaf_pack.xml`, `rafeeq_trip_reminders_fired.xml`, `transport_prices.xml` | public month table, version counters, fire-once timestamps, the transport refresh stamp | `SealedPrefs` (no raw `getSharedPreferences(...).edit()` is left in the app) |
| `shared_prefs/rafeeq_widget_radio.xml` | the radio widget's pending/playing state and its failure line | `SealedPrefs` |
| `files/vault_docs.json` | the vault's document list: ids, dates, count, and the PIN-sealed rows | `FileVaultDocuments(file, seal)` |
| `files/crash-reports/*.txt` | the last crash, with the screens the person was on | `CrashReports` |

Values written by an older build are still read: a value without the seal's prefix is handed back
untouched, and the one-time sweep below seals it. Nothing disappears on upgrade.

**Read and write must be on the same side of the seal.** A file written sealed and read raw does not fail
loudly: it reads as a value nobody wrote, and the screen draws its empty or default state over data that is
there. The prayer widget was exactly that for one merge (the snapshot written through `SealedPrefs`, read
through `getSharedPreferences`), so the rule is checked as a whole rather than per file:
`grep -rn "\.edit()\|getSharedPreferences" app/src/main | grep -v "/storage/"` must be empty, and a new
preferences file is sealed from the first line that touches it.

## Key and format

Two levels, and the reason is speed:

1. `AndroidKeyStore` holds one AES-256-GCM key, alias `rafeeq_local_seal_v1`, generated on first use
   (`setUserAuthenticationRequired(false)` — the widget, the adhan alarm and the boot receiver must read
   with the screen locked).
2. That key wraps one random 32-byte **data key** (DEK). The wrapped DEK lives in
   `shared_prefs/rafeeq_local_keys.xml` as `dek1`, base64. The DEK itself never touches the disk.
3. Every value is sealed with the DEK in memory. One Keystore call per process, microseconds per value.
   Calling the Keystore per value would cost milliseconds each, and the launch path reads a few dozen
   values — that is the read speed this must not break.

Envelope, text values (SharedPreferences):

```
rfq1:<base64 iv(12)>:<base64 ciphertext+tag(128-bit)>
```

Envelope, files:

```
"RFQS1" | iv(12) | ciphertext+tag
```

The tag is the point: a value edited on disk fails to open instead of opening as something else. Three
outcomes are kept apart everywhere — sealed-and-opened, plain (pre-seal), and unreadable — because a
caller that cannot tell them apart draws an empty screen over somebody's data.

Nothing about the key is backed up: `android:allowBackup="false"` already meant preferences never left the
device, and a Keystore key would not leave it either. The restore paths are the app's own: the vault
backup on Drive, and Firestore sync.

## What is deliberately not sealed, and why

These are public or non-personal, and sealing them would cost read speed or a dependency for no privacy:

- `files/datapacks/*`, `assets` — the published service/school/product data every install gets.
- `files/mushaf/*` — the 604 Quran page images (~80 MB). Encrypting them would mean decrypting every page
  on every scroll, and they are public content.
- `files/adhan/*.ogg` — downloaded adhan recordings (public).
- `shared_prefs/hijri_months.xml` — the Dar al-Ifta month table (public file).
- `files/transportPrices/*` — the published transport price files the app caches (public data).
- `files/prayer-card-bg.webp` — the dashboard's published card picture (a marketing asset, not the
  person's photo; the picker only ever writes what the dashboard published).
- `shared_prefs/rafeeq_local_keys.xml` — holds nothing but the wrapped data key; it cannot be sealed
  with the key it carries.
- `shared_prefs/datapacks.xml`, `shared_prefs/mushaf_pack.xml`, `shared_prefs/rafeeq_trip_reminders_fired.xml`
  — version counters and fire-once timestamps, no personal content.
- `cacheDir/shared/*` — files written only to be handed to another app through the share sheet; the
  receiving app must be able to read them.
- `databases/trains.db` (Room) — the cached timetable, station and fare data, plus anonymous crowd
  reports. Encrypting a Room database needs SQLCipher, a new dependency this repo does not carry. The
  personal part of the trains module (the trip log, the saved reminder) lives in `rafeeq_local` and is
  sealed.
- **Key names** stay readable (values do not). That is how the standard Android approach works too, and it
  reveals which features a person used, not what they wrote.
- Non-string values written straight to a preferences file (`Kit.kt`'s two debug-only ints) are left alone.

## Sync and restore are untouched

- Sync reads through the same `KeyValueStore`, so `SyncPayloads` sees plain text and uploads byte-identical
  payloads to Firestore. `SyncMerge`, the first-sync rule, hashes and `SyncMeta` all behave exactly as
  before.
- A downloaded document is applied through the store's `set`, which seals it on the way to disk.
- The vault half of sync (`VaultSync`) already uploaded ciphertext only; the file seal is below it and
  changes nothing about what travels.
- The vault backup/restore (`VaultRestore`, Drive) works on documents read through `VaultDocuments`, i.e.
  after the file is opened.

Encrypting the Firestore payloads end-to-end is a different decision and is **not** done here: it would
need a key-recovery story for a reinstall, and it would change the shape of what other clients read. Say
so before assuming it.

## Migration

`SealMigration.start(context)` runs once per process, on its own thread, from `MainActivity.onCreate`:

1. Every string in the four preferences files is sealed in place. Each write is a compare-and-set: the
   value is rewritten only if what is on disk is still what was read, so a document saved while the sweep
   runs is never replaced with an older copy.
2. `files/vault_docs.json` and the crash reports are sealed through a temp file and a rename, so a phone
   that loses power mid-write keeps the last complete file.
3. A marker (`rfq_seal_migrated_v1`) is written last; later launches skip the sweep.

The list of files lives in one place, `SealedPrefsFiles.ALL`, because two readers depend on it: the sweep
seals what is there, and the locked-out check decides whether a device without a key is new or locked out.
Two lists drifted on 19 Dec: one of them named `transport_prices` while the store's own constant says
`transportPrices`, so the real file was outside the sweep and the list claimed coverage it did not have.
`scripts/seal-list-guard.py` now compares the list with the code in both directions (a sealed file that is
not listed, and a listed name no code uses), and `scripts/pre-push-check.py` runs it.

`SealSweep.sweep` / `SealSweep.sealFile` are the pure half and are covered by unit tests
(`SealSweepTest`).

## Writing over data that cannot be opened

The seal can fail one honest way: the key is gone. Then every sealed value reads as unreadable, and a save
would otherwise write over the only copy of somebody's data. Two rules stop that:

- **Nothing is written over.** Before a write replaces a value that cannot be opened, the old bytes are
  copied, once, to `rfq_lost:<key>` in the same store (raw ciphertext, not re-sealed). A second write does
  not replace that copy, so the oldest and most complete one survives. The new value is still written:
  refusing the save would mean the person's new entry silently does not save.
- **The person is told.** `SealHealth` counts every value that failed to open in this process, and «حسابي»
  shows one line above the build number when the count is above zero: «في داتا محلية مش قادرة تتفتح على
  الجهاز ده». It is a system state, not a design element: caption size, danger colour, one line, nothing
  else changes. The count is not persisted; the same values are found again on the next launch.

## Failure modes

- **No usable Keystore, and nothing sealed on the device yet** (an OEM build that refuses AES-GCM): the
  provider returns null and every store passes plain values through, exactly as before this branch.
  `LocalSealProvider.status()` says `unavailable`. An app that cannot encrypt must still open.
- **No wrapped key, but sealed data on disk** (the Keystore entry or `rafeeq_local_keys.xml` is gone while
  the sealed values remain): the device is **locked out**, not new. `SealPresence` looks for the seal's own
  marks (`rfq1:` in the preferences it writes, `RFQS1` on the files) before any new key is made, and the
  provider answers `locked-out` instead of generating one. Reads come back unreadable, the counter rises,
  the account line appears, and the rule above keeps every write from destroying what it cannot read.
  Without this check the app would look like a first run and the first save would overwrite real data.
- **A value that does not open** (key gone, bytes edited): read as `null`, counted in
  `SealedKeyValueStore.unreadable`, and left on disk untouched. Never answered with a guess and never with
  `""`.
- **The vault file does not open**: `VaultDocumentsUnreadableException`, the same rule the class already
  applied to a corrupt plain file — every mutation is refused so a nearly empty file cannot replace it.
- **A crash report that does not open**: shown as nothing rather than as base64 noise.

## Cost

Measured on a desktop JVM with the compiled classes (indicative, not a phone):

| Value size | seal or open |
| --- | --- |
| 200 B | ~12 µs |
| 4 KB | ~21 µs |

The first read of a process also pays one Keystore unwrap (~1–5 ms). A `Cipher` is kept per thread
(`ThreadLocal`) because `Cipher.getInstance` alone costs more than the AES pass it exists to do.

## What a device test still has to prove

This branch is verified on the JVM (31 tests: envelope, tamper detection, legacy passthrough, migration
rules, sealed vault file, plus a compile check of the Android-facing classes against the Android 14
framework jar). Not verified on a phone:

- the Keystore key is created and unwrapped on a real device, including after a reboot;
- the widget, the adhan alarm and the boot receiver read a sealed snapshot with the screen locked;
- an upgrade from the current Play build keeps every value (the sweep + legacy passthrough);
- expenses, chats, goals and the vault survive a sign-out/sign-in and a Firestore restore;
- a device whose wrapped key is deleted shows the account line and keeps the unreadable bytes
  (`SealPresence` + the locked-out path), which is the one failure this branch cannot rehearse on a JVM.
