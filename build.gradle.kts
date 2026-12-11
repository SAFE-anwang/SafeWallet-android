// Top-level build file where you can add configuration options common to all sub-projects/modules.

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.parcelize) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}

// Force every com.zodl.android module onto the version in libs.versions.toml so
// transitive POMs (which may still name a floating -SNAPSHOT) cannot drift.
subprojects {
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "com.zodl.android") {
                useVersion(libs.versions.zcashSdk.get())
                because("Pin Zodl Zcash artifacts to ${libs.versions.zcashSdk.get()}")
            }
        }
    }
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
