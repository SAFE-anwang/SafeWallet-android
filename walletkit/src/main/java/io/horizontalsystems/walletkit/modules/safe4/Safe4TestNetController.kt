package io.horizontalsystems.walletkit.modules.safe4

import io.horizontalsystems.marketkit.SafeExtend
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.entities.EnabledWallet

/**
 * Cross-module hooks for SAFE4 mainnet/testnet switching.
 * [walletkit] owns the toggle; [:app] registers lock-sync / SafeInfo side effects.
 */
object Safe4TestNetController {
    @Volatile
    var onBeforeSwitch: (() -> Unit)? = null

    @Volatile
    var onAfterSwitch: (() -> Unit)? = null

    /**
     * After [SafeExtend.isSafe4TestNet] is updated: re-seed Safe4USDT contract and
     * remap enabled wallets that pointed at the other network's USDT address.
     */
    fun applySafe4UsdtForCurrentNetwork() {
        try {
            val from = if (SafeExtend.isSafe4TestNet) {
                SafeExtend.SAFE4_USDT_ADDRESS
            } else {
                SafeExtend.SAFE4_USDT_TESTNET_ADDRESS
            }
            val to = SafeExtend.currentSafe4UsdtAddress
            App.marketKit.ensureSafeFourUsdt()
            migrateEnabledSafe4Usdt(from, to)
        } catch (_: Exception) {
            // App may not be fully initialized during early preference writes
        }
    }

    private fun migrateEnabledSafe4Usdt(fromAddress: String, toAddress: String) {
        val storage = App.enabledWalletsStorage
        val fromNeedle = "eip20:$fromAddress"
        val toTokenQueryId = "safe4-coin|eip20:$toAddress"
        val toUpdate = storage.enabledWallets.mapNotNull { wallet ->
            if (wallet.tokenQueryId.contains(fromNeedle, ignoreCase = true)) {
                EnabledWallet(
                    tokenQueryId = toTokenQueryId,
                    accountId = wallet.accountId,
                    walletOrder = wallet.walletOrder,
                    coinName = wallet.coinName,
                    coinCode = wallet.coinCode,
                    coinDecimals = wallet.coinDecimals,
                    coinImage = wallet.coinImage
                ) to wallet
            } else null
        }
        if (toUpdate.isEmpty()) return
        storage.delete(toUpdate.map { it.second })
        storage.save(toUpdate.map { it.first })
    }
}
