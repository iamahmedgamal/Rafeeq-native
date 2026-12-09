plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("com.google.devtools.ksp") }

// The web client id lives in google-services.json, which is gitignored, so a clean checkout has to compile
// without it: read the OAuth client out of the file when it is present, and hand the app an empty string when
// it is not. MainActivity then stays on SignedOut instead of pointing at a string resource that only the
// google-services plugin can generate.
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

// Paparazzi renders screenshots through its own bundled layoutlib, and 1.3.4 was built against AGP 8.3.2 while
// this module runs AGP 8.5.2. The shots live in src/screenshotTest/kotlin and join the test source set only when
// -Ppaparazzi=true is passed, so the build that ships never loads the plugin or compiles a shot.
val withPaparazzi = providers.gradleProperty("paparazzi").orNull?.toBoolean() == true
if (withPaparazzi) {
  apply(plugin = "app.cash.paparazzi")
}

android {
  namespace = "eg.rafeeq.app"
  compileSdk = 34
  defaultConfig {
    // The version the store already carries: an update has to install over 2.10.56, and this build is the
    // approved 2.10.58 / 400. It is read from here everywhere it is shown (profile line, support metadata).
    applicationId = "eg.rafeeq.app"; minSdk = 26; targetSdk = 34; versionCode = 400; versionName = "2.10.58"
    buildConfigField("String", "WEB_CLIENT_ID", "\"$webClientId\"")
  }
  buildFeatures { compose = true; buildConfig = true }
  composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
  if (withPaparazzi) sourceSets.getByName("test").java.srcDir("src/screenshotTest/kotlin")
}
dependencies {
  testImplementation("androidx.compose.ui:ui-tooling-preview")
  debugImplementation("androidx.compose.ui:ui-tooling")
  testImplementation("junit:junit:4.13.2")
  testImplementation("org.json:json:20240303")
  implementation(platform("androidx.compose:compose-bom:2024.06.00"))
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.activity:activity-compose:1.9.0")
  // Firestore for the support portal. The google-services plugin is applied below only when the config file is
  // present, so the build stays green on a machine without it while the dependencies are already resolved.
  implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
  implementation("com.google.firebase:firebase-firestore-ktx")
  implementation("com.google.firebase:firebase-auth-ktx")
  implementation("com.google.android.gms:play-services-auth:21.2.0")
  // The six-hourly floor under the alarm window. 2.9.1 is the newest line that builds against compileSdk 34
  // (its aar-metadata says minCompileSdk=34); 2.10.0 and later require compileSdk 35.
  implementation("androidx.work:work-runtime-ktx:2.9.1")
  // Trains module: Room cache (day boards, timetables, stations, fare bands, crowd reports) + the
  // FusedLocationProviderClient the trip-tracking service uses + viewModelScope for its ViewModel.
  implementation("androidx.room:room-runtime:2.6.1")
  implementation("androidx.room:room-ktx:2.6.1")
  ksp("androidx.room:room-compiler:2.6.1")
  implementation("com.google.android.gms:play-services-location:21.3.0")
  implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.2")
}

// google-services.json is not in the tree (it carries the project's client config). Applying the plugin without
// it fails the build, so it is applied only when the file is there.
if (googleServicesFile.exists()) { apply(plugin = "com.google.gms.google-services") }

tasks.withType<Test> { maxHeapSize = "600m" }
