# Device coverage: what can be proven where

Written 12 Dec 2026 for Muse's review, after the code checks went green
(https://github.com/iamahmedgamal/Rafeeq-native/actions/runs/49028850989: both flavours compiled, the 814-test JVM suite
passed, zero artifacts). Nothing here starts a run, uploads a file, calls a payment service, submits a receipt or deploys.

## What exists on this machine

No Android SDK, no `adb`, no `emulator`, no `sdkmanager`, no `/dev/kvm`. A local emulator is **not possible** here, so the
artifact-free paths are JVM-only (unit tests, optionally Robolectric), or one CI job that asserts instead of uploading.

Paparazzi 1.3.4 is on the test classpath, but the ~50 shot files are excluded from execution unless `-Ppaparazzi=true`,
by the owner's decision that stale goldens fail on pixels rather than code. Using it for new coverage would switch the
whole shot source set back on, so it is not the right vehicle for these assertions.

## Matrix

| # | What must be proven | Artifact-free path | Device needed? |
|---|---|---|---|
| 1 | The Plans entry opens the paywall on the **website** build (locked theme, ProWall, vault wall, family wall) | Today: source-gate tests, green. Stronger: Robolectric + Compose UI test that clicks each locked card and asserts the paywall route. | No |
| 2 | Synthetic receipt flow (InstaPay/PayPal -> Pro) | Web repo: Firestore emulator with synthetic documents; the receipt path never calls Play. No live provider, no real receipt. | No |
| 3 | Seeded data survives the update (old WebView app -> native) | Today: `LegacyImportSyntheticTest` proves the parser keeps the keys and counts the vault documents. The real retention (install old APK, install new APK, read the data) | Yes |
| 4 | Mandatory updater blocks with no dismiss | Today: `UpdateCheckTest` logic. Stronger: Robolectric render asserting no dismiss action and the update action present. | No |
| 5 | Audible playback | Today: `AudioEngineListenPlayerTest` + `PlaybackOwnershipTest`. That sound actually comes out | Yes (sound only) |
| 6 | Vault PIN is masked | Today: `VaultPinMaskingTest` (source gate). Stronger: Robolectric semantics assert that the field carries `Password()`. | No |
| 7 | A Play account that already owns a plan gets no second checkout | Today: `PlayOwnershipGuardTest` with a fake gateway. Real Play needs an activated product, a licence tester and the deployed allow-list (below). | Yes + Console + deploy |
| 8 | Correct flavour: the website build sells manually, the Play build sells only through Play | Today: `BuildConfig.PLAY_BUILD` source gates. Stronger: the same Robolectric render per flavour. | No |

## Limitations, exactly

**Signing continuity.** Verified on 12 Dec: the Play App Signing certificate SHA-256 **matches the public website APK
v2.10.56 certificate exactly** (`8bb2c35b779b56aa6c1957831ab12ed11aef40865dfeb79294f942cdb3d53c73`, from the release
manifest), so the two channels share one certificate and a site-installed app and a Play-installed app can update each
other in place. That parity is evidence about **those existing artifacts only**. It is not proof that the new candidate
can be signed with that key and accepted as an update, and it says nothing about data retention across the update.
The native module carries `applicationId = eg.rafeeq.app` (same as the live app), `versionCode` 451 for the website
flavour and 452 for Play, so 452 outranks a live 451. But the native repo has **no release signing**: both CI workflows
build debug only, and the key exists solely as secrets in the web repo (`ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASS`,
`KEY_ALIAS`, `KEY_PASS`). Proving the update still needs a signed release build (the keystore and the owner's go) and a
real install-over test; no key handling and no run were done on the strength of the parity check.

**Play licence tester and activation.** `rafeeq_pro_quarterly` is saved as an **inactive draft**: no account, tester or
otherwise, can buy it. Row 7 therefore cannot be exercised until the base plan is activated (a Console change needing its
own approval) and a licence tester is signed into Play on the device. A tester purchase is still a real order at zero
cost, so it is a money action with an undo path, not a rehearsal.

**Production server prerequisite.** `play_verify` runs on Cloudflare Pages and needs `PLAY_SERVICE_ACCOUNT_JSON` plus the
product allow-list. The quarterly id exists only in local code today; the deployed function still refuses it with
`product_not_allowed`, and whether `PLAY_PRO_PRODUCTS` is set in the Cloudflare project is still unread. So a real
quarterly purchase depends on a production deploy, which is out of scope, and on reading that environment first.

## Proposed next step (preparation only)

Add `robolectric` and `androidx.compose.ui:ui-test-junit4` to the test dependencies, enable
`testOptions.unitTests.isIncludeAndroidResources`, and write the four assertion tests for rows 1, 4, 6 and 8. They run in
the existing artifact-free job, need no device, and would close everything on this matrix except rows 3, 5 (sound) and 7,
which stay device work.
