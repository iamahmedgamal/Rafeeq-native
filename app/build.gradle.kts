plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("com.google.devtools.ksp") }

// The web client id lives in google-services.json, which is gitignored, so a clean checkout has to compile
// without it: read the OAuth client out of the file when it is present, and hand the app an empty string when
// it is not. MainActivity then stays on SignedOut instead of pointing at a string resource that only the
// google-services plugin can generate. CI is the exception: the workflows pass -PrequireGoogleServices=true,
// and the gate below fails the build loudly when the file is absent there, so CI never silently ships a build
// whose Google sign-in cannot work.
// The number already published on Play. The site build carries it, the Play build carries the next one; see the
// channel note in the android block.
// One number for both channels (main, 22 Dec). The old rule kept the Play build one ahead, which reads as a safety
// margin and is the opposite: Android refuses to install a lower versionCode over a higher one, so a Play build at
// 476 made the site build at 475 un-installable for exactly the people who came from the store. The published pair
// 465/464 is that defect happening, not an old artifact. Both flavours carry playVersionCode now, and it moves once
// per release; a Play upload still needs the next number, which is what bumping this line gives it.
// 478 (23 Dec, main): 477 went to the phone twice - the release before it stopped at the unit tests, so nothing
// was published and the counter never moved, and a build number that repeats is a build nobody is offered as an
// update. This line stays a plain literal on purpose: it is the one number a person greps for, and the release
// workflow does not parse this file at all - it reads the versionCode out of the built APK with aapt and reports
// that, which is why a wrong literal here shows up as a wrong build number, not as a failed release.
// 480 (23 Dec, main): 479 is the build Ahmed has on his phone, so the next release has to be 480 - a build number
// that repeats is a build nobody is offered as an update, and two APKs with one number is worse than a slow counter.
// 482 (main, 24 Dec): 481 is on Play, so the build Ahmed installs takes 482 - an APK with the number already
// published is never offered as an update. The number lives here, where it is greppable, not in a workflow env.
// 483 (main, 24 Dec): 482 was handed over at 13:36 with a different signature, and two files with one number
// is a build nobody can tell apart - Play refuses a repeated versionCode and a phone offers neither. This build
// takes 483.
// 484 (main, 24 Dec): 483 exists as an artifact from run #136 with a different signature, so the big build takes
// the next number - two files with one number is a build nobody can tell apart.
// 536 (main, 27 Dec): 533 is the site build on Ahmed's phone, so the next release takes 535 on the site and the
// Play flavour stays one ahead at 536. Bumping only this line left the site literal at 533 (main caught it), which
// would have shipped an APK with the same number as the one already installed - no update offered.
// 537 (27 Dec 2026): 535 is the build handed over, so the next release takes 536 on the site and the Play
// flavour stays one ahead at 537. Both literals move together - bumping one left a duplicate number twice tonight.
// 538 (27 Dec 2026): the round after 536 - the mosque clear of the date line, the small card's zero, the
// expenses figure on one axis, the keyboard frame in the harness. Site 537, Play flavour 538.
// 539 (27 Dec 2026): 538 is installed on Ahmed's phone, so the next release takes 539 on the site and the Play
// flavour stays one ahead at 540. The round: the Ramadan line off the countdown at a phone's 350x190, the
// expenses figure's cents following the amount instead of the card's width, and the six commits of the
// independent 27 Dec review. Site 538, Play flavour 539.
// 540 (27 Dec 2026): 539 was handed over at 19:45 and is installed, so this round takes 540 on the site and 541
// on Play. The round: the mosque out of the stretched background into its own 42dp drawing (it crossed the date
// line at every card height), the countdown's cap following its row, and the picker preview regenerated from a
// real 4x2 frame - the shipped 574x498 raster was a 4x2 drawn at 191x166 and fitXY squashed it into the cell.
// Site 539, Play flavour 540.
// 541 (27 Dec 2026): 540 was handed over the same evening, so this round takes 541 on the site and 542 on Play.
// The round: the first-run crash - a BoxWithConstraints inside the home expenses card sat under a Row measured
// with IntrinsicSize.Min, so the intrinsic pass threw at 393dp where the two cards go side by side. The card
// takes its width from the parent now. Site 540, Play flavour 541.
// 542 (27 Dec 2026): 541 was never published - the mosque drew in #06191C on a card of the same darkness and
// disappeared on the dark widget, so 541 is held and this round takes 542 on the site and 543 on Play. The
// round: the mosque reads on dark, amoled and night (#2E6B66 / #12332F), and nothing else changed.
// 543 (27 Dec 2026): 542 was built and went green (run 52172334976) but main superseded it before it was handed
// over, so it was never published and never sent - the number is spent and not reused. This round takes 543 on
// the site and 544 on Play. The round: the mosque is composited into the card bitmap and anchored to the strip's
// measured top (50/168 of the card height), the products tile is called «بدّل منتجك» again and can no longer be
// hidden by a dashboard flag, and the widget picker retries the app row.
// 545 (27 Dec 2026): 543 was built green (run 52176598914) but held - the expenses screen carried two
// «سجّل المصروف» buttons, the card's focusing the field and the form's saving, so a tap that matched by text saved
// nothing and said nothing. 543 is dead, never sent. This round takes 545 on the site and 546 on Play, and both
// buttons now go through one decision (empty amount focuses, anything typed saves). Site 545, Play flavour 546.
// 549 (28 Dec 2026): the build that carries the Cairo fallback label (the writer's «مصر · القاهرة» read as the
// default, screens #1367 on df2f1f0f), the vault's unreadable-document guard with its test, and items 21/23 off
// Main. 548 is spent: it was built in android-release #86 from 6cd6c990 and never published, and a number that
// was built is never reused. Site 549, Play flavour 550.
// 551/552 (30 Dec 2026): the move to Play. 550 was never uploaded. The site build's last release takes 551 and shows
// MoveToPlayGate; the Play build takes 552, one above it, so the store installs over the site APK with the data kept.
// 553 (30 Dec 2026): the «الأفق» redesign made official. Play only; 552 is the build in Google review and is never
// reused. The site build stays at 551, below it, so the store still installs over the site APK.
val playVersionCode = 553

// A rebuild can take a higher number without editing the file: -PrafeeqVersionCode=479 or RAFEEQ_VERSION_CODE=479.
// The literal above stays the floor and stays greppable for the workflow's guard.
val rafeeqVersionCodeOverride = (providers.gradleProperty("rafeeqVersionCode").orNull
    ?: System.getenv("RAFEEQ_VERSION_CODE"))?.toIntOrNull()

val googleServicesFile = file("google-services.json")
val webClientId: String = if (googleServicesFile.exists()) {
  @Suppress("UNCHECKED_CAST")
  val json = groovy.json.JsonSlurper().parse(googleServicesFile) as Map<String, Any?>
  @Suppress("UNCHECKED_CAST")
  val clients = json["client"] as? List<Map<String, Any?>>
  clients.orEmpty()
    .filter { client ->
      val info = client["client_info"] as? Map<*, *>
      val androidInfo = info?.get("android_client_info") as? Map<*, *>
      androidInfo?.get("package_name") == "eg.rafeeq.app"
    }
    .flatMap { client -> (client["oauth_client"] as? List<Map<String, Any?>>).orEmpty() }
    .firstOrNull { client -> (client["client_type"] as? Number)?.toInt() == 3 }
    ?.get("client_id") as? String ?: ""
} else ""

// Fail loudly in CI when the config file is absent, instead of silently producing a build whose Google
// sign-in stays SignedOut. The gate only fires when -PrequireGoogleServices=true is passed (the workflows
// pass it); a plain local build keeps the empty-string fallback above and still compiles on a clean
// checkout. Deviation from the brief's letter, on purpose: the brief asks for the file to be present, and
// a hard failure on every machine would break clean checkouts. CI is where a crippled build must be
// impossible; local is where it must still compile.
if (providers.gradleProperty("requireGoogleServices").orNull?.toBoolean() == true && !googleServicesFile.exists()) {
  throw org.gradle.api.GradleException(
    "google-services.json is missing from app/ but -PrequireGoogleServices=true was passed. " +
    "CI must inject it from the GOOGLE_SERVICES_JSON secret before building; refusing to " +
    "produce a build whose Google sign-in can never work."
  )
}
if (providers.gradleProperty("requireGoogleServices").orNull?.toBoolean() == true && webClientId.isBlank()) {
  throw org.gradle.api.GradleException(
    "google-services.json does not contain a web OAuth client for eg.rafeeq.app; refusing to produce a release with unusable Google sign-in."
  )
}

// Paparazzi renders screenshots through its own bundled layoutlib, and 1.3.4 was built against AGP 8.3.2 while
// this module runs AGP 8.5.2. The plugin itself loads only when -Ppaparazzi=true is passed, but the shots
// live in src/test (not src/screenshotTest), so they compile on every test run — the Paparazzi library
// below is therefore an unconditional test dependency, not a flagged one.
val withPaparazzi = providers.gradleProperty("paparazzi").orNull?.toBoolean() == true
if (withPaparazzi) {
  apply(plugin = "app.cash.paparazzi")
}

android {
  namespace = "eg.rafeeq.app"
  // Paparazzi 1.3.4 renders against SDK 34 only, so a screenshot run may pass -PcompileSdk=34; every real build is 36.
  compileSdk = providers.gradleProperty("compileSdk").orNull?.toInt() ?: 36
  defaultConfig {
    // Debug-only tooling: the widget gallery and the UiAutomator test are instrumented, never shipped.
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // Single version source: versionName here + playVersionCode above; read from BuildConfig everywhere shown.
    // 2.12.0 (main, 20 Dec): the number a person reads in «عن التطبيق» still said 2.11.1, so someone who
    // installed the new APK had no way to see they had an update. This build carries the adhan audio inside the
    // APK, the moved transit data and the notification work - not another 2.11.1.
    // versionCode 461 (main, 20 Dec): build 460 was published and then a clean build shipped the same number, so
    // nobody holding the first file could tell them apart. Every uploaded build gets its own number from now on.
    applicationId = "eg.rafeeq.app"; minSdk = 24; targetSdk = 36; versionName = "2.12.0"
    buildConfigField("String", "WEB_CLIENT_ID", "\"$webClientId\"")
  }
  // Two channels, one app. Both carry the same applicationId and the same signing key, so a phone never ends up
  // with two Rafeeqs and a person's data stays where it is; what differs is what the build offers. The Play
  // build sells only through Play (Google refuses a digital sale outside its billing), the website build keeps
  // the manual route the owner designed.
  //
  // versionCode: the Play build is always ahead of the site build, and the site build has its own literal below.
  // Ahmed's rule: someone holding the site APK must still be able to install the Play build afterwards, and
  // Android refuses a lower number - so the site number stays below playVersionCode, and the two never share a
  // number with a file already handed over. After a Play upload takes N, the next site build takes the next free
  // number and playVersionCode moves above it.
  flavorDimensions += "channel"
  productFlavors {
    create("website") {
      dimension = "channel"
      // 458: the site APK has to install over 457, which is what is on the phone today. playVersionCode stays at
      // 453, so the Play flavour is still 454 and the "Play one ahead" rule needs a playVersionCode bump before
      // the next Play upload (parent's call, 19 Dec).
      // Every published build takes the next number: an APK with the same versionCode as the one already on a
      // phone is never offered as an update, so a repeated number means the build shipped and nobody can receive
      // it. 458 went out on 18 and 19 December for that reason (main, 19 Dec).
      // 460: 459 was published on 19 December from 0fdf117f, and the same number twice is an APK nobody is offered
      // as an update (main, 19 Dec). playVersionCode is 460 too, so the Play flavour is 461.
      // 461 (main, 20 Dec): build 460 was already published as a site APK, and bumping playVersionCode alone left
      // this line at 460 - the release workflow then built "build461" whose versionCode was still 460, a duplicate
      // that reaches nobody who already installed the app. The site build carries its own published number here,
      // and the Play build stays one ahead (playVersionCode 461 -> 462).
      // 462 (main, 21 Dec): v2.12.0-build461 is published with versionCode 461, so a build from this head carried
      // the same number and would install over nothing. The site build takes 462 and the Play build 463.
      // 465 (main, 22 Dec): the 22 Dec build carried 464, the same number as the APK already on the phone, so it
      // was not an update. Every published build takes the next number; the Play flavour is playVersionCode + 1.
      // 467 (22 Dec): 466 was built and handed over but never published; the band, the avatar face and the
      // line-height sweep go out as the next number anyway — a build number is never reused, and the Play
      // flavour stays one ahead (playVersionCode 467 -> 468).
      // 468 (22 Dec): the transport skeleton and the two empty states that now carry their action. The site
      // build takes 468 and the Play flavour stays one ahead (playVersionCode 468 -> 469).
      // 469 (22 Dec): the mushaf handover items that are logic — the bars re-hide after a dialog and after a
      // return from the background, and a tap on the empty ground clears the verse selection and toggles the
      // chrome. Site 469, Play flavour one ahead (playVersionCode 469 -> 470).
      // 470 (22 Dec): the Mushaf reader owns the whole window — the shell drops its status-bar padding while the
      // reader is open, so the page no longer starts below a 50dp pure-black strip. Site 470, Play 471.
      // 471 (22 Dec): the Mushaf reader paints the window's own background with the page ground while it is open,
      // so the strip the hidden bars leave behind is the page colour on every API, not the theme's black.
      // 472 (22 Dec): the Mushaf reader lays the window out behind the system bars while it is open, so the strip
      // the hidden bars leave behind is the page itself instead of the system's black.
      // 473 (22 Dec): 472's frame still began with 135 rows of (0,0,0), so the window itself was not covering that
      // strip: the reader now extends into the display cutout while it is open, and the shell paints the reader's
      // own ground behind it. Site 473, Play flavour one ahead (playVersionCode 473 -> 474).
      // 474 (22 Dec): the voice expense button works. RECORD_AUDIO is declared (the recogniser needs it) and asked
      // at the tap; the screen now says which thing happened — heard, refused, no on-device recogniser, or nothing
      // captured — instead of «تعذر التقاط الصوت» for all four. Site 474, Play flavour one ahead (475).
      // 475 (22 Dec): the plan-4 batch — monochrome icon, 82% sheets, splash, prayer alert text, one row for
      // notifications and permissions, line-height tokens, six touch targets, and the digits test. Site 475, Play
      // flavour one ahead (476).
      // 477 (23 Dec): 476 is the build on the phone, so this build takes 477 - both flavours read the one counter.
      // 485 (main, 24 Dec): two APKs carrying 484 came out of two different heads (fab1f25a and a60672dc), and
      // that is a build nobody can tell apart. 483 and 484 are already taken by two shipped APKs with a different
      // signature, so the site build takes 485 and the Play counter moves to 486: the site build stays BELOW the
      // Play one (Ahmed's rule - someone holding the site APK must still be able to install the Play build later,
      // and Android refuses a lower number), and neither number repeats a file already handed over.
      // 490 (main, 25 Dec): the 13-patch device-feedback tree is a new build, and 488 is the APK already on the
      // phone — a repeated number is an update nobody is offered. Site 490, Play flavour one ahead (491).
      // 491 (main, 26 Dec): 490 is on Ahmed's phone from the night's second delivery, and a build carrying the
      // same number is an update nobody is offered. The site build takes 491; the Play flavour stays one ahead
      // through playVersionCode.
      // 493 (26 Dec): 492 was handed over from 37de138c, so the widget-fix build takes the next number - the
      // same number twice with a different sha is a build nobody can tell apart.
      // 495 (26 Dec): 493 was delivered as the site APK and 494 as the Play bundle, so the widget-design build
      // starts above both: site 495, Play flavour 496 (playVersionCode 496).
      // 515 (26 Dec): 513/514 were the 4x1 probe build handed over, so the gallery-content fix and the
      // dead-key cleanup take the next numbers. Site 515, Play flavour 516 (playVersionCode 516).
      // 517 (26 Dec): 515/516 were handed over, so the widget palette/theme work and the four vault
      // data-loss fixes take the next numbers. Site 517, Play flavour 518 (playVersionCode 518).
      // 519 (27 Dec): the widget design pass is a different build from the 517 that was handed over,
      // so it takes the next free numbers. Site 519, Play flavour 520 (playVersionCode 520).
      // 521 (27 Dec): the merged design pass (board layouts + Arena cards/palette) is its own build.
      // Site 521, Play flavour 522 (playVersionCode 522).
      // 523 (27 Dec): the picker previews and the 4x3/2x2 shapes join the design pass.
      // Site 523, Play flavour 524 (playVersionCode 524).
      // 525 (27 Dec): the last design build before the frame matrix - every shape on the drawn card.
      // Site 525, Play flavour 526 (playVersionCode 526).
      // 527/529 (27 Dec): the pixel-review fixes. 527 (875cabef) was built and handed over, so the
      // corrected build took the next free pair: site 529, Play flavour 530 (playVersionCode 530).
      // 531 (27 Dec): the font-1.3 frames found the 110dp card losing its time and the capsule
      // growing past its cap. Site 531, Play flavour 532 (playVersionCode 532).
      // 533 (27 Dec): the review round - the picker previews pinned dark and readable, the prayer widget's
      // drawn card as the default, the radio and expenses shapes, the service card's 2x2 case grid.
      // Site 533, Play flavour 534 (playVersionCode 534).
      // 535 (27 Dec): the 320dp fixes (the five tabs wrap 3+2 instead of splitting a word, the place line reads
      // complete) and the widget guard retargeted to the shipped 4x2. Site 535, Play flavour 536 (playVersionCode 536).
      // 536 (27 Dec 2026): the widget round - the mosque at 85%, the date line at 11sp without the year, the countdown
      // at zero, the ink bounds per line, the sun's light ring, the budget line in whole pounds. Site 536, Play 537.
      // 537 (27 Dec 2026): build 536 is the APK handed over, so the site card takes the next number and the Play
      // flavour stays one ahead (playVersionCode 538).
      // 547 (28 Dec 2026): 545/546 were built from 6053458d; this head is different code, so it takes a fresh
      // pair and skips 546 (already used as that build's Play flavour). Site 547, Play flavour 548.
      versionCode = rafeeqVersionCodeOverride ?: 551
      buildConfigField("boolean", "PLAY_BUILD", "false")
      val crowdPilot = providers.gradleProperty("trainCrowdPilot").orNull == "true"
      buildConfigField("boolean", "TRAIN_CROWD_PILOT", crowdPilot.toString())
      manifestPlaceholders["trainCrowdPilotEnabled"] = crowdPilot.toString()
    }
    create("play") {
      dimension = "channel"
      versionCode = rafeeqVersionCodeOverride ?: playVersionCode
      buildConfigField("boolean", "PLAY_BUILD", "true")
      buildConfigField("boolean", "TRAIN_CROWD_PILOT", "false")
    }
  }
  buildTypes {
    // A design preview that installs beside the real app (Horizon redesign, 30 Dec 2026): its own package suffix and
    // the debug key, so it never replaces or reads the installed Rafeeq and its data. It exists only when
    // -PdesignPreview=true is passed; every release, Play and site build is exactly as before.
    if (providers.gradleProperty("designPreview").orNull == "true") {
      create("design") {
        // Shrunk like a release and for real phones only (arm64), so the file is small enough to download on a
        // phone: the first debug-based preview was 59 MB.
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        ndk { abiFilters += listOf("arm64-v8a") }
        applicationIdSuffix = ".design"
        versionNameSuffix = "-horizon"
        signingConfig = signingConfigs.getByName("debug")
        matchingFallbacks += listOf("release")
      }
    }
    // Play readiness (Muse, 16 Dec): release was the implicit default — no minify, no
    // resource shrink, so the AAB shipped every dex and resource whole. Signing stays
    // with the authority holder's keystore (never in the repo); bundlePlayRelease is
    // the Play artifact, assembleWebsiteRelease the site APK.
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      ndk {
        // The shipped ABIs, and no x86_64 (main, 28 Dec 2026). LiteRT 1.0.1's x86_64 native library is linked
        // p_align = 0x1000 (4 KB) and Play's «16 KB memory page sizes» rule is checked on the 64-bit libraries that
        // ship; arm64-v8a is 0x4000, armeabi-v7a is 32-bit and exempt. Debug keeps every ABI, so the emulator test
        // (expenses-save) still runs on x86_64 exactly as before - the filter is about what is published, not about
        // what is developed on.
        abiFilters += listOf("arm64-v8a", "armeabi-v7a")
      }
    }
  }
  buildFeatures { compose = true; buildConfig = true }
  composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
  compileOptions {
    // Android 7 (API 24/25) has no java.time / java.util.Base64 on device; core library
    // desugaring bundles them (119 files use java.time). Without this the app crashes on
    // Android 7 at first prayer-time computation. Notification channels and adaptive
    // icons are already guarded / in mipmap-anydpi-v26, with legacy mipmap PNGs below 26.
    isCoreLibraryDesugaringEnabled = true
    sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17
  }
  kotlinOptions { jvmTarget = "17" }
  // The orphaned transportPrices *.json.gz files were deleted 2026-12-17 (the index
  // references plain .json only). The !*.gz pattern stays as a guard so a stray .gz
  // asset can never reintroduce the duplicate-resources merge error (CI run #16).
  aaptOptions { ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~:!*.gz" }
  // The shot sources live in ONE tree, src/screenshotTest/kotlin. They used to be copied into src/test as well,
  // and the line below added the second copy on top of the first, so every Paparazzi run died on "Redeclaration"
  // for every shot class and no shot could be rendered at all. The src/test copies are gone; this directory is the
  // only home, and it is only on the source set when the plugin is on.
  if (withPaparazzi) sourceSets.getByName("test").java.srcDir("src/screenshotTest/kotlin")
}
// Paparazzi golden screenshot tests are OUT of CI by Ahmed's decision: the design is still
// changing, so the golden PNGs are stale by definition and any run comparing against them fails on pixels,
// not code. The shot sources are therefore excluded from the test source set unless -Ppaparazzi=true is
// passed (local recording/verification later); logic tests stay and keep running in CI. Both excludes are
// needed: the java-side exclude alone does not filter .kt files for KotlinCompile — the Kotlin plugin
// reads its own kotlin source set, so the kotlin-side exclude is the one that matters.
// Patterns verified by reading every test file at head c19a2879: each *ShotTest/*Shots file and the
// 10 named files below import app.cash.paparazzi / use paparazzi.snapshot; zero logic tests match.
val shotExcludes = listOf(
  "**/*ShotTest.kt",
  "**/*Shots.kt",
  "**/HomeGate320Test.kt",
  "**/HomeGate411Test.kt",
  "**/Inbox320Test.kt",
  "**/InboxTest.kt",
  "**/PlayVariantTest.kt",
  "**/SchoolsRender320Test.kt",
  "**/SchoolsRender411Test.kt",
  "**/TourTest.kt",
  "**/TutorialTest.kt",
  "**/ZoomTest.kt"
)
if (!withPaparazzi) {
  android.sourceSets.getByName("test").java.exclude(*shotExcludes.toTypedArray())
  kotlin {
    sourceSets {
      getByName("test") {
        kotlin.exclude(*shotExcludes.toTypedArray())
      }
      // Run #31: compileDebugUnitTestKotlin compiles the variant `debugUnitTest` source set,
      // not the shared `test` one, so the shared-test excludes above had no effect at all.
      // The same patterns must also land on the variant source sets. findByName is
      // null-tolerant: if a variant source set does not exist (yet) at configuration time,
      // skip silently — a throw here would break the whole build (assemble + tests).
      listOf("debugUnitTest", "releaseUnitTest").forEach { variantName ->
        findByName(variantName)?.kotlin?.exclude(*shotExcludes.toTypedArray())
      }
    }
  }
  // Second attempt after evaluation: variant source sets may only be created once the Android
  // plugin has created its variants. Same null-tolerant lookup, same silent skip.
  afterEvaluate {
    kotlin {
      sourceSets {
        listOf("debugUnitTest", "releaseUnitTest").forEach { variantName ->
          findByName(variantName)?.kotlin?.exclude(*shotExcludes.toTypedArray())
        }
      }
    }
  }
}
dependencies {
  coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
  // Run #24: the ~50 Paparazzi shot files live in src/test, so every testDebugUnitTest compiles them
  // while the Paparazzi library was never on the test classpath. 1.3.4 matches this module
  // (Kotlin 1.9.24, compileSdk 34); the plugin is already declared at the same version in the
  // root build file.
  testImplementation("app.cash.paparazzi:paparazzi:1.3.4")
  testImplementation("androidx.compose.ui:ui-tooling-preview")
  debugImplementation("androidx.compose.ui:ui-tooling")
  testImplementation("junit:junit:4.13.2")
  androidTestImplementation("androidx.test.ext:junit:1.2.1")
  androidTestImplementation("androidx.test:runner:1.6.2")
  androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
  // The expenses-save judge (main, 28 Dec 2026): a Compose test drives the screen in the app process,
  // so the answer to "did the save write anything" does not depend on an adb harness reaching the form.
  // The BOM is declared for implementation only, so the test configurations need it of their own or the
  // artifact resolves with no version at all (run 52187164635: "Could not find androidx.compose.ui:ui-test-junit4:.").
  androidTestImplementation(platform("androidx.compose:compose-bom:2024.06.00"))
  androidTestImplementation("androidx.compose.ui:ui-test-junit4")
  debugImplementation(platform("androidx.compose:compose-bom:2024.06.00"))
  debugImplementation("androidx.compose.ui:ui-test-manifest")
  testImplementation("org.json:json:20240303")
  implementation(platform("androidx.compose:compose-bom:2024.06.00"))
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.activity:activity-compose:1.9.0")
  // The launch screen (plan 4.4): the window that exists between the tap and the first Compose frame used to be the
  // bare theme background, so a cold start read as a flicker before the app appeared. SplashScreen draws the brand
  // mark on the same surface for that moment and hands over to Theme.Rafeeq.
  implementation("androidx.core:core-splashscreen:1.0.1")
  // Firestore for the support portal. The google-services plugin is applied below only when the config file is
  // present, so the build stays green on a machine without it while the dependencies are already resolved.
  implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
  implementation("com.google.firebase:firebase-firestore-ktx")
  implementation("com.google.firebase:firebase-auth-ktx")
  // FCM token only (sync/FcmTokenSync.kt): a plain Maven artifact through the bom, so a clean
  // checkout without google-services.json still compiles — the google-services plugin above
  // is already conditional, and the token code guards on FirebaseApp presence at runtime.
  implementation("com.google.firebase:firebase-messaging-ktx")
  implementation("com.google.firebase:firebase-crashlytics-ktx")
  implementation("com.google.android.gms:play-services-auth:21.2.0")
  // The six-hourly floor under the alarm window. 2.9.1 is the newest line that builds against compileSdk 34
  // (its aar-metadata says minCompileSdk=34); 2.10.0 and later require compileSdk 35.
  implementation("androidx.work:work-runtime-ktx:2.9.1")
  // Play in-app review (30 Dec 2026): free, the store's own sheet, asked at a good moment only (core/ReviewMoment.kt).
  implementation("com.google.android.play:review-ktx:2.0.2")
  // Trains module: Room cache (day boards, timetables, stations, fare bands, crowd reports) + the
  // FusedLocationProviderClient the trip-tracking service uses + viewModelScope for its ViewModel.
  implementation("androidx.room:room-runtime:2.6.1")
  implementation("androidx.room:room-ktx:2.6.1")
  ksp("androidx.room:room-compiler:2.6.1")
  implementation("com.google.android.gms:play-services-location:21.3.0")
  implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.2")
  // lifecycle-viewmodel-compose provides androidx.lifecycle.viewmodel.compose.viewModel(),
  // used by transit/bus/BusWiring.kt and trains/TrainsWiring.kt (both failed with
  // "Unresolved reference: compose" on that import because this artifact was missing).
  implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
  // Barcode scanning (products): CameraX + ZXing, offline decode.
  // 1.4.2, not 1.3.4 (main, 25 Dec, from Play's policy status): every 1.3.x ships
  // libimage_processing_util_jni.so with p_align = 0x1000 (4 KB) in its LOAD segments, and Play's
  // «App must support 16 KB memory page sizes» rule rejects updates that carry one. 1.4.0 is the first
  // version built with 16 KB alignment; 1.4.2 is the newest of that line, and the four artifacts move
  // together so no module keeps the old prebuilt. Verified after the build by reading the ELF program
  // headers out of the produced APK, not by the version number.
  implementation("androidx.camera:camera-core:1.4.2")
  implementation("androidx.camera:camera-camera2:1.4.2")
  implementation("androidx.camera:camera-lifecycle:1.4.2")
  implementation("androidx.camera:camera-view:1.4.2")
  // LiteRT 1.0.1, for the on-device half of the Fajr photo check (Ahmed's spec via main, 28 Dec 2026): it runs the
  // exact EfficientNet-Lite0 int8 file main measured, and DawnAssetsTest pins that file by size and sha256.
  //
  // 1.0.1 and not 2.5.0, decided on measurement rather than on being newest. 2.5.0 ships litert-api built with Kotlin
  // metadata 2.4.0 while this tree compiles with 1.9 (compile-check #426), and it has no Java-only variant; the only
  // ways to take it were a project-wide -Xskip-metadata-version-check or a Kotlin/AGP upgrade, both refused (main,
  // 28 Dec 2026) because they cost the whole project for one inference library. 1.0.1 carries no Kotlin metadata at
  // all, and its libtensorflowlite_jni.so is linked p_align = 0x4000 on arm64-v8a - the 64-bit ABI that ships.
  //
  // The other half of that choice is the release ABI filter in buildTypes below: 1.0.1's x86_64 library is 4 KB
  // aligned, so x86_64 is kept out of RELEASE only. Play checks the 16 KB rule on the 64-bit libraries that ship,
  // armeabi-v7a is 32-bit and exempt, and debug keeps every ABI so the emulator test stays exactly as it was.
  implementation("com.google.ai.edge.litert:litert:1.0.1") {
    // The AAR carries both the interpreter and the native library; its transitive graph is not used here.
    isTransitive = false
  }
  implementation("com.google.ai.edge.litert:litert-api:1.0.1") {
    isTransitive = false
  }
  implementation("com.google.zxing:core:3.5.3")
  implementation("com.google.guava:guava:32.1.3-android")
  // Play Billing Library 8.3.0, the Java artifact: Google requires 8.0.0 or newer for updates, and this
  // module compiles with Kotlin 1.9.24 while billing-ktx 8.3.0 ships Kotlin 2.2 metadata, which this
  // compiler refuses. The plain artifact carries the same API with no Kotlin metadata, so the language
  // version stays where the rest of the tree is. The 8 API breaks are migrated in PlayBilling.kt
  // (enablePendingPurchases now takes PendingPurchasesParams, and queryProductDetailsAsync answers with
  // QueryProductDetailsResult).
  implementation("com.android.billingclient:billing:8.3.0")
}

// google-services.json is not in the tree (it carries the project's client config). Applying the plugin without
// it fails the build, so it is applied only when the file is there.
// Crashlytics (30 Dec 2026, Ahmed approved free crash reporting): rides the same gate as google-services, because the
// SDK only starts when Firebase does. A clean checkout without the file builds without both, exactly as before. The
// local report (core/CrashReports.kt) stays: it chains to Crashlytics' handler and still offers the share line.
if (googleServicesFile.exists()) {
  apply(plugin = "com.google.gms.google-services")
  apply(plugin = "com.google.firebase.crashlytics")
}

tasks.withType<Test> {
    maxHeapSize = "600m"
    // Run #32: the source-set exclude above is a NO-OP in practice — the shot tests still compiled AND
    // ran (1012 ran, 400 NPE'd at the snapshot helper because the Paparazzi plugin is gated behind
    // -Ppaparazzi=true, which CI does not pass). Exclude them at the TEST-RUNNER layer instead: they
    // still compile (the compile signal is the value — every #24-#31 blockage was a stale shot-test
    // reference caught at compile time), but they are never executed. Patterns are CLASS names, not file
    // paths; verified by reading: zero logic tests match any of them. Gated on !withPaparazzi so a local
    // -Ppaparazzi=true run still executes the shots for recording/verification. Run #33 proved the filter works (373 fewer tests, 0 *ShotTest ran) but
    // "*Shots" missed numbered classes (LaneDFSurfaceShots2/3/4) and HeroNarrowTest was unclassified;
    // "*Shots*" (contains) + "*HeroNarrowTest" close both gaps.
    if (!withPaparazzi) {
        filter {
            excludeTestsMatching("*ShotTest")
            excludeTestsMatching("*Shots*")
            excludeTestsMatching("*HeroNarrowTest")
            excludeTestsMatching("*HomeGate320Test")
            excludeTestsMatching("*HomeGate411Test")
            excludeTestsMatching("*Inbox320Test")
            excludeTestsMatching("*InboxTest")
            excludeTestsMatching("*PlayVariantTest")
            excludeTestsMatching("*SchoolsRender320Test")
            excludeTestsMatching("*SchoolsRender411Test")
            excludeTestsMatching("*TourTest")
            excludeTestsMatching("*TutorialTest")
            excludeTestsMatching("*ZoomTest")
        }
    }
}

