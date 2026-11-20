package io.horizontalsystems.walletkit.modules.safe4

/**
 * Cross-module hooks for SAFE4 mainnet/testnet switching.
 * [walletkit] owns the toggle; [:app] registers lock-sync / SafeInfo side effects.
 */
object Safe4TestNetController {
    @Volatile
    var onBeforeSwitch: (() -> Unit)? = null

    @Volatile
    var onAfterSwitch: (() -> Unit)? = null
}
