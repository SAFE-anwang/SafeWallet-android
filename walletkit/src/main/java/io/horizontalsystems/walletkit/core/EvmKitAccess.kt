package io.horizontalsystems.walletkit.core

import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.entities.Account

/**
 * Facade for EVM kit access from walletkit without depending on walletkit-chain-evm.
 * Installed by EvmChainPlugin at init to avoid circular module dependency.
 */
object EvmKitAccess {
    interface Provider {
        fun getReceiveAddressHex(account: Account, blockchainType: BlockchainType): String?
        fun getPrivateKeyHex(blockchainType: BlockchainType): String?
        fun resyncSafeFour()
    }

    @Volatile
    var provider: Provider? = null

    fun getReceiveAddressHex(account: Account, blockchainType: BlockchainType): String? =
        provider?.getReceiveAddressHex(account, blockchainType)

    fun getPrivateKeyHex(blockchainType: BlockchainType): String? =
        provider?.getPrivateKeyHex(blockchainType)

    fun resyncSafeFour() {
        provider?.resyncSafeFour()
    }
}