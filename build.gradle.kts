// Top-level build file where you can add configuration options common to all sub-projects/modules.

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.parcelize) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}

// Zodl Zcash SDK POMs declare lightwallet-client as mutable 3.2.0-SNAPSHOT.
// Sonatype often drops SNAPSHOT maven-metadata while keeping the timestamped
// artifacts we pin in libs.versions.toml / verification-metadata.xml — force
// every com.zodl.android module onto that unique build so resolve cannot ask
// for floating -SNAPSHOT metadata.
subprojects {
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "com.zodl.android") {
                useVersion(libs.versions.zcashSdk.get())
                because("Pin Zodl Zcash artifacts to timestamped snapshot ${libs.versions.zcashSdk.get()}")
            }
        }
    }
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
