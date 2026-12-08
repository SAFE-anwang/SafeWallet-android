package io.horizontalsystems.walletkit.core

import io.horizontalsystems.walletkit.entities.Account

/**
 * Facade for Solana address/signing access from walletkit without depending on
 * walletkit-chain-solana. Installed by SolanaChainPlugin at register time.
 */
object SolanaKitAccess {
    interface Provider {
        fun getAddress(account: Account): String?
    }

    @Volatile
    var provider: Provider? = null

    fun getAddress(account: Account): String? = provider?.getAddress(account)
}
