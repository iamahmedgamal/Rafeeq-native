// KSP is mapped straight to its implementation module. The plugin marker
// (com.google.devtools.ksp:com.google.devtools.ksp.gradle.plugin) failed to
// resolve in CI ("was not found") on the video2/report39 branches even though
// 1.9.24-1.0.20 exists on Maven Central and the repositories below already
// listed google(), mavenCentral() and gradlePluginPortal(); resolving the
// implementation module directly removes that marker lookup from the build.
// Keep this version in step with the Kotlin/KSP versions in the root
// build.gradle.kts.
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.google.devtools.ksp") {
                useModule("com.google.devtools.ksp:symbol-processing-gradle-plugin:1.9.24-1.0.20")
            }
        }
    }
}
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "RafeeqNative"
include(":app")
