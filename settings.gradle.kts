pluginManagement {
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/central") }
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/central") }
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        google()
        mavenCentral()
        mavenLocal()
        maven { url = uri("https://jitpack.io") }
        // Zodl Zcash SDK. Zodl publishes no releases to Maven Central, only snapshots to the
        // Sonatype snapshot repository, so zcashSdk pins a timestamped (unique) snapshot build
        // and gradle/verification-metadata.xml pins its checksums: a re-upload of the same
        // -SNAPSHOT version cannot change what the app builds against.
        maven {
            url = uri("https://central.sonatype.com/repository/maven-snapshots/")
            content { includeGroup("com.zodl.android") }
        }
    }
}

rootProject.name = "SafeWallet"

include(":app")
include(":ui")
include(":walletkit")
include(":walletkit-chain-zano")
include(":walletkit-chain-monero")
include(":walletkit-chain-zcash")
include(":walletkit-chain-solana")
include(":walletkit-chain-stellar")
include(":walletkit-chain-xrp")
include(":walletkit-chain-near")
include(":walletkit-chain-ton")
include(":walletkit-chain-tron")
include(":walletkit-chain-thorchain")
include(":walletkit-chain-bitcoin")
include(":walletkit-chain-evm")
include(":components:icons")
include(":components:chartview")
include(":subscriptions-core")
if (file("subscriptions-google-play").exists()) {
    include(":subscriptions-google-play")
}
include(":subscriptions-dev")
include(":subscriptions-fdroid")

include(":components:views")
//include ':components:snackbar'
include(":components:seekbar")
include(":components:chartview")

includeFlat("bitcoin-kit-android")
include(":bitcoin-kit-android:bitcoincore")     // Bitcoin Core
include(":bitcoin-kit-android:bitcoinkit")      // Bitcoin kit
include(":bitcoin-kit-android:dashkit")         // Dash kit
include(":bitcoin-kit-android:bitcoincashkit")  // Bitcoin Cash kit
include(":bitcoin-kit-android:litecoinkit")     // Litecoin kit
include(":bitcoin-kit-android:dogecoinkit")     // Litecoin kit
include(":bitcoin-kit-android:hodler")          // Hodler
include(":bitcoin-kit-android:tools")           // Checkpoint syncer
include(":bitcoin-kit-android:safekit")
include(":bitcoin-kit-android:ecashkit")

includeFlat("market-kit-android")
include(":market-kit-android:marketkit")

includeFlat("ethereum-kit-android")
include(":ethereum-kit-android:ethereumkit")
include(":ethereum-kit-android:erc20kit")
include(":ethereum-kit-android:uniswapkit")
include(":ethereum-kit-android:oneinchkit")
include(":ethereum-kit-android:nftkit")
include(":ethereum-kit-android:wsafekit")

includeFlat("solana-kit-android")
include(":solana-kit-android:solanakit")

//includeFlat("near-android-kit")
//include(":near-android-kit:nearkit")

//include(":vpn")

//include("telegram:TMessagesProj")

include(":dapp-core")
if (file("dapp-wallet-connect").exists()) {
    include(":dapp-wallet-connect")
}
