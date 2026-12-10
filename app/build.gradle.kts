plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("com.google.devtools.ksp") }

// The web client id lives in google-services.json, which is gitignored, so a clean checkout has to compile
// without it: read the OAuth client out of the file when it is present, and hand the app an empty string when
// it is not. MainActivity then stays on SignedOut instead of pointing at a string resource that only the
// google-services plugin can generate. CI is the exception: the workflows pass -PrequireGoogleServices=true,
// and the gate below fails the build loudly when the file is absent there, so CI never silently ships a build
// whose Google sign-in cannot work.
val googleServicesFile = file("google-services.json")
val webClientId: String = if (googleServicesFile.exists()) {
  @Suppress("UNCHECKED_CAST")
  val json = groovy.json.JsonSlurper().parse(googleServicesFile) as Map<String, Any?>
  @Suppress("UNCHECKED_CAST")
  val clients = json["client"] as? List<Map<String, Any?>>
  clients.orEmpty()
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
  compileSdk = 34
  defaultConfig {
    // The version the store already carries: the latest published build is 427 (on Ahmed's phone,
    // 2026-12-10), so this build is the approved 2.10.59 / 428 and installs over it. It is read from
    // here everywhere it is shown (profile line, support metadata).
    applicationId = "eg.rafeeq.app"; minSdk = 26; targetSdk = 34; versionCode = 428; versionName = "2.10.59"
    buildConfigField("String", "WEB_CLIENT_ID", "\"$webClientId\"")
  }
  buildFeatures { compose = true; buildConfig = true }
  composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
  // Temporary workaround until the orphaned transportPrices *.json.gz files are deleted
  // via a real checkout (snapshot-push cannot delete): the .json twins already carry the
  // data and the index references no .gz file, so AAPT ignores them and the duplicate-
  // resources merge error (CI run #16) goes away. Delete the .gz files properly later.
  aaptOptions { ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~:!*.gz" }
  if (withPaparazzi) sourceSets.getByName("test").java.srcDir("src/screenshotTest/kotlin")
}

// Paparazzi golden screenshot tests are OUT of CI by Ahmed's decision (2026-12-10): the design is still
// changing, so the golden PNGs are stale by definition and any run comparing against them fails on pixels,
// not code. The shot sources are therefore excluded from the test source set unless -Ppaparazzi=true is
// passed (local recording/verification later); logic tests stay and keep running in CI. Both excludes are
// needed: the java-side exclude alone does not filter .kt files for KotlinCompile — the Kotlin plugin
// reads its own kotlin source set, so the kotlin-side exclude is the one that matters.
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
    }
  }
}

dependencies {
  // Run #24: the ~50 Paparazzi shot files live in src/test, so every testDebugUnitTest compiles them
  // while the Paparazzi library was never on the test classpath. 1.3.4 matches this module
  // (Kotlin 1.9.24, compileSdk 34); the plugin is already declared at the same version in the
  // root build file.
  testImplementation("app.cash.paparazzi:paparazzi:1.3.4")
  implementation("androidx.core:core-ktx:1.12.0")
  implementation("androidx.activity:activity-compose:1.8.2")
  implementation("androidx.compose.ui:ui:1.5.4")
  implementation("androidx.compose.ui:ui-graphics:1.5.4")
  implementation("androidx.compose.ui:ui-tooling-preview:1.5.4")
  implementation("androidx.compose.material3:material3:1.2.1")
  implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
  implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
  implementation("androidx.navigation:navigation-compose:2.7.6")
  implementation("androidx.datastore:datastore-preferences:1.1.1")
  implementation("androidx.room:room-runtime:2.6.1")
  implementation("androidx.room:room-ktx:2.6.1")
  implementation("androidx.security:security-crypto:1.1.0-alpha06")
  implementation("com.google.code.gson:gson:2.10.1")
  implementation("com.google.firebase:firebase-auth:22.3.0")
  implementation("com.google.firebase:firebase-firestore:24.10.0")
  implementation("com.google.firebase:firebase-messaging:23.4.0")
  implementation("com.google.firebase:firebase-crashlytics:18.6.0")
  implementation("com.google.firebase:firebase-analytics:21.5.0")
  implementation("com.google.firebase:firebase-appcheck-playintegrity:17.1.2")
  implementation("com.google.firebase:firebase-appcheck-debug:17.1.2")
  implementation("com.google.android.gms:play-services-location:21.0.1")
  implementation("com.google.android.gms:play-services-auth:20.7.0")
  implementation("com.google.code.gson:gson:2.10.1")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
  implementation("io.coil-kt:coil-compose:2.5.0")
  implementation("androidx.compose.ui:ui-text-google-fonts:1.5.4")
  ksp("androidx.room:room-compiler:2.6.1")
  debugImplementation("androidx.compose.ui:ui-tooling:1.5.4")
  debugImplementation("androidx.compose.ui:ui-test-manifest:1.5.4")
  testImplementation("junit:junit:4.13.2")
  testImplementation("androidx.compose.ui:ui-test-junit4:1.5.4")
  testImplementation("org.json:json:20230618")
}
