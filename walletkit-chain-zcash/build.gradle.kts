plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

android {
    namespace = "io.horizontalsystems.walletkit.chain.zcash"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

configurations.configureEach {
    resolutionStrategy {
        // SDK module metadata still requests lightwallet-client:3.2.0-SNAPSHOT;
        // pin to the same timestamped build as libs.versions.toml.
        force("com.zodl.android:lightwallet-client:${libs.versions.zcashSdk.get()}")
        force("com.zodl.android:zcash-android-sdk:${libs.versions.zcashSdk.get()}")
        force("com.zodl.android:zcash-android-backend:${libs.versions.zcashSdk.get()}")
        force("com.zodl.android:zcash-android-sdk-slipstream:${libs.versions.zcashSdk.get()}")
    }
}

dependencies {
    compileOnly(project(":walletkit"))

    api(libs.zcash.android.sdk)
    implementation(libs.zcash.android.backend)
    implementation(libs.zcash.android.slipstream)
    implementation(libs.zcash.android.lightwallet.client)

    testImplementation(libs.junit)
}

// Forward -PupdateParityFixture=true to the test JVM so ChainBehaviorParityTest can
// regenerate its golden fixture (see docs/Walletkit-Modularization-Plan.md).
tasks.withType<Test>().configureEach {
    systemProperty(
        "updateParityFixture",
        providers.gradleProperty("updateParityFixture").getOrElse("false")
    )
}
