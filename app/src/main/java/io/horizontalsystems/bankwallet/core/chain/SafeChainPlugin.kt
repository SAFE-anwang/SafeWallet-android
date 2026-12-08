package io.horizontalsystems.bankwallet.core.chain

import com.anwang.safewallet.safekit.MainNetSafe
import io.horizontalsystems.bankwallet.core.adapters.SafeAdapter
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.IAdapter
import io.horizontalsystems.walletkit.core.managers.RestoreSettings
import io.horizontalsystems.walletkit.core.managers.syncMode
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.chain.bitcoin.BitcoinFamilyPlugin
import io.horizontalsystems.walletkit.modules.address.AddressHandlerBase58
import io.horizontalsystems.walletkit.modules.address.IAddressHandler
import io.horizontalsystems.walletkit.modules.send.address.BitcoinAddressValidator
import io.horizontalsystems.walletkit.modules.send.address.EnterAddressValidator

/**
 * SAFE3 (BlockchainType.Safe) — Bitcoin-family UTXO chain via safekit.
 * Must be registered in [io.horizontalsystems.walletkit.core.chain.ChainRegistry]
 * or AdapterFactory returns null and balance sync stays failed.
 */
class SafeChainPlugin : BitcoinFamilyPlugin() {
    override val blockchainType: BlockchainType = BlockchainType.Safe

    override fun createAdapter(wallet: Wallet, restoreSettings: RestoreSettings): IAdapter? {
        if (wallet.token.type !is TokenType.Native) return null
        return try {
            val syncMode = btcBlockchainManager.syncMode(blockchainType, wallet.account.origin)
            SafeAdapter(wallet, syncMode, App.backgroundManager)
        } catch (e: Exception) {
            null
        }
    }

    override fun clearAccountData(accountId: String) {
        SafeAdapter.clear(accountId)
    }

    override fun addressHandlers(): List<IAddressHandler> {
        val network = MainNetSafe()
        return listOf(AddressHandlerBase58(network, blockchainType))
    }

    override fun addressValidator(token: Token): EnterAddressValidator =
        BitcoinAddressValidator(token, App.adapterManager)
}
