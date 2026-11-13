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
    namespace = "io.horizontalsystems.walletkit.chain.evm"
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

    // Use includeFlat local ethereum kits (matches :app project deps).
    api(project(":ethereum-kit-android:ethereumkit"))
    api(project(":ethereum-kit-android:erc20kit"))
    api(project(":ethereum-kit-android:uniswapkit"))
    api(project(":ethereum-kit-android:oneinchkit"))
    api(project(":ethereum-kit-android:nftkit"))

    implementation(libs.kotlinx.coroutines.android)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-reactive:${libs.versions.coroutines.get()}")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-rx2:${libs.versions.coroutines.get()}")

    testImplementation(libs.junit)
}
