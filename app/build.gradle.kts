plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("app.cash.paparazzi") }
android {
  namespace = "eg.rafeeq.app"
  compileSdk = 34
  defaultConfig { applicationId = "eg.rafeeq.app"; minSdk = 24; targetSdk = 34; versionCode = 1; versionName = "3.0.0-native-dev" }
  buildFeatures { compose = true }
  composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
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
}

// google-services.json is not in the tree (it carries the project's client config). Applying the plugin without
// it fails the build, so it is applied only when the file is there.
if (file("google-services.json").exists()) { apply(plugin = "com.google.gms.google-services") }

tasks.withType<Test> { maxHeapSize = "600m" }
