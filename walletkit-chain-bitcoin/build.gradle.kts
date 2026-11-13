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
    namespace = "io.horizontalsystems.walletkit.chain.bitcoin"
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

dependencies {
    compileOnly(project(":walletkit"))

    // Use includeFlat local kits to avoid duplicating JitPack AARs (e.g. dashj-bls).
    api(project(":bitcoin-kit-android:bitcoincore"))
    api(project(":bitcoin-kit-android:bitcoinkit"))
    api(project(":bitcoin-kit-android:dashkit"))
    api(project(":bitcoin-kit-android:bitcoincashkit"))
    api(project(":bitcoin-kit-android:litecoinkit"))
    api(project(":bitcoin-kit-android:ecashkit"))
    api(project(":bitcoin-kit-android:hodler"))
    api(project(":bitcoin-kit-android:dogecoinkit"))
    api(libs.kit.fee.rate)

    testImplementation(libs.junit)
}

