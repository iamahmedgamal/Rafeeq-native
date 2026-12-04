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
}

tasks.withType<Test> { maxHeapSize = "600m" }
