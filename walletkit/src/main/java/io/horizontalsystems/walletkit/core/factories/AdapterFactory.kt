package io.horizontalsystems.walletkit.core.factories

import android.content.Context
import android.util.Log

import io.horizontalsystems.walletkit.core.adapters.*
import io.horizontalsystems.walletkit.core.adapters.BitcoinAdapter
import io.horizontalsystems.walletkit.core.adapters.BitcoinCashAdapter
import io.horizontalsystems.walletkit.core.adapters.DashAdapter
import io.horizontalsystems.walletkit.core.adapters.ECashAdapter
import io.horizontalsystems.walletkit.core.adapters.Eip20Adapter
import io.horizontalsystems.walletkit.core.adapters.EvmAdapter
import io.horizontalsystems.walletkit.core.adapters.EvmTransactionsAdapter
import io.horizontalsystems.walletkit.core.adapters.JettonAdapter
import io.horizontalsystems.walletkit.core.adapters.LitecoinAdapter
import io.horizontalsystems.walletkit.core.adapters.MoneroAdapter
import io.horizontalsystems.walletkit.core.adapters.SolanaAdapter
import io.horizontalsystems.walletkit.core.adapters.SolanaTransactionConverter
import io.horizontalsystems.walletkit.core.adapters.SolanaTransactionsAdapter
import io.horizontalsystems.walletkit.core.adapters.SplAdapter
import io.horizontalsystems.walletkit.core.adapters.StellarAdapter
import io.horizontalsystems.walletkit.core.adapters.StellarAssetAdapter
import io.horizontalsystems.walletkit.core.adapters.StellarTransactionsAdapter
import io.horizontalsystems.walletkit.core.adapters.TonAdapter
import io.horizontalsystems.walletkit.core.adapters.TonTransactionConverter
import io.horizontalsystems.walletkit.core.adapters.TonTransactionsAdapter
import io.horizontalsystems.walletkit.core.adapters.Trc20Adapter
import io.horizontalsystems.walletkit.core.adapters.TronAdapter
import io.horizontalsystems.walletkit.core.adapters.TronTransactionConverter
import io.horizontalsystems.walletkit.core.adapters.TronTransactionsAdapter
import io.horizontalsystems.walletkit.core.adapters.ZanoAdapter
import io.horizontalsystems.walletkit.core.adapters.zcash.ZcashAdapter
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.BackgroundManager
import io.horizontalsystems.walletkit.core.chain.ChainRegistry
import io.horizontalsystems.walletkit.core.IAdapter
import io.horizontalsystems.walletkit.core.ICoinManager
import io.horizontalsystems.walletkit.core.ILocalStorage
import io.horizontalsystems.walletkit.core.ITransactionsAdapter
import io.horizontalsystems.walletkit.core.managers.BtcBlockchainManager
import io.horizontalsystems.walletkit.core.managers.EvmBlockchainManager
import io.horizontalsystems.walletkit.core.managers.EvmLabelManager
import io.horizontalsystems.walletkit.core.managers.EvmSyncSourceManager
import io.horizontalsystems.walletkit.core.managers.MoneroNodeManager
import io.horizontalsystems.walletkit.core.managers.RestoreSettingsManager
import io.horizontalsystems.walletkit.core.chain.ChainRegistry
import io.horizontalsystems.walletkit.core.managers.SolanaKitManager
import io.horizontalsystems.walletkit.core.managers.StellarKitManager
import io.horizontalsystems.walletkit.core.managers.TonKitManager
import io.horizontalsystems.walletkit.core.managers.TronKitManager
import io.horizontalsystems.walletkit.core.managers.ZanoKitManager
import io.horizontalsystems.walletkit.core.managers.ZcashLightWalletEndpointManager
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.transactions.TransactionSource
import io.horizontalsystems.marketkit.models.TokenType

class AdapterFactory(
    private val context: Context,
    private val evmBlockchainManager: EvmBlockchainManager,
    private val evmSyncSourceManager: EvmSyncSourceManager,
    private val backgroundManager: BackgroundManager,
    private val restoreSettingsManager: RestoreSettingsManager,
    private val coinManager: ICoinManager,
    private val evmLabelManager: EvmLabelManager,
    private val localStorage: ILocalStorage,
) {

    fun getAdapterOrNull(wallet: Wallet) = try {
        getAdapter(wallet)
    } catch (e: Throwable) {
        Log.e("AAA", "get adapter error", e)
        null
    }

    private fun getAdapter(wallet: Wallet) = when (val tokenType = wallet.token.type) {
        is TokenType.Derived -> registryAdapter(wallet)
        is TokenType.AddressTyped -> registryAdapter(wallet)
        TokenType.Native -> registryAdapter(wallet)
        is TokenType.Eip20 -> registryAdapter(wallet)
        is TokenType.Spl -> registryAdapter(wallet)
        is TokenType.Jetton -> registryAdapter(wallet)
        is TokenType.Asset -> registryAdapter(wallet)
        is TokenType.XrpAsset -> registryAdapter(wallet)
        is TokenType.Nep141 -> registryAdapter(wallet)
        is TokenType.ThorchainAsset -> registryAdapter(wallet)
        is TokenType.ZanoAsset -> registryAdapter(wallet)
        is TokenType.Unsupported -> null
    }

    private fun registryAdapter(wallet: Wallet): IAdapter? =
        ChainRegistry[wallet.token.blockchainType]?.createAdapter(
            wallet,
            restoreSettingsManager.settings(wallet.account, wallet.token.blockchainType),
        )

    fun unlinkAdapter(wallet: Wallet) {
        ChainRegistry[wallet.transactionSource.blockchain.type]?.unlink(wallet.account)
    }

    fun unlinkAdapter(transactionSource: TransactionSource) {
        ChainRegistry[transactionSource.blockchain.type]?.unlink(transactionSource.account)
    }
}
