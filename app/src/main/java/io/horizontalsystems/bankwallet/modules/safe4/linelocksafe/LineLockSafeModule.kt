package io.horizontalsystems.bankwallet.modules.safe4.linelocksafe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.HSCaution
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.isNative
import io.horizontalsystems.bankwallet.entities.Address
import io.horizontalsystems.bankwallet.entities.toWalletKit
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.amount.AmountValidator
import io.horizontalsystems.walletkit.modules.amount.SendAmountService
import io.horizontalsystems.walletkit.modules.balance.token.TokenTransactionsService
import io.horizontalsystems.bankwallet.modules.safe4.linelocksafe.lockinfo.LineLockInfoViewModel
import io.horizontalsystems.walletkit.modules.send.evm.SendEvmAddressService
import io.horizontalsystems.walletkit.modules.transactions.NftMetadataService
import io.horizontalsystems.walletkit.modules.transactions.TransactionRecordRepository
import io.horizontalsystems.walletkit.modules.transactions.TransactionSyncStateRepository
import io.horizontalsystems.walletkit.modules.transactions.TransactionViewItemFactory
import io.horizontalsystems.walletkit.modules.transactions.TransactionsRateRepository
import io.horizontalsystems.walletkit.modules.xrate.XRateService
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import java.math.BigDecimal
import java.math.RoundingMode

object LineLockSafeModule {

    class Factory(val wallet: Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val adapter = (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter) ?: throw IllegalArgumentException("SendEthereumAdapter is null")

            val amountValidator = AmountValidator()
            val coinMaxAllowedDecimals = wallet.token.decimals

            val amountService = SendAmountService(
                amountValidator,
                wallet.token.coin.code,
                adapter.balanceData.available.setScale(coinMaxAllowedDecimals, RoundingMode.DOWN),
                wallet.token.type.isNative
            )
            val xRateService = XRateService(App.marketKit, App.currencyManager.baseCurrency)
            val addressService = SendEvmAddressService()
            addressService.setAddress(Address(adapter.evmKitWrapper.evmKit.receiveAddress.hex).toWalletKit())
            val rpcBlockchainSafe4 = adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4

            return LineLockSendSafeViewModel(
                wallet,
                amountService,
                addressService,
                adapter.evmKitWrapper.evmKit,
                coinMaxAllowedDecimals,
                xRateService,
                rpcBlockchainSafe4,
                App.connectivityManager
            ) as T
        }
    }


    class LinLockInfoFactory(
        private val wallet: Wallet,
        private val showUnlockedOnly: Boolean = false,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {

            val tokenTransactionsService = TokenTransactionsService(
                wallet,
                TransactionRecordRepository(App.transactionAdapterManager),
                TransactionsRateRepository(App.currencyManager, App.marketKit),
                TransactionSyncStateRepository(App.transactionAdapterManager),
                App.contactsRepository,
                NftMetadataService(App.nftMetadataManager),
                App.spamManager,
                App.transactionAdapterManager
            )

            return LineLockInfoViewModel(
                wallet,
                tokenTransactionsService,
                TransactionViewItemFactory(App.evmLabelManager, App.contactsRepository, App.balanceHiddenManager, App.localStorage),
                showUnlockedOnly = showUnlockedOnly,
            ) as T
        }
    }

    data class LineLockSafeUiState(
        val sendEnable: Boolean,
        val availableBalance: BigDecimal,
        val amountCaution: HSCaution?,
        val fiatMaxAllowedDecimals: Int,
        val times: String?,
        val startMonth: String?,
        val intervalMonth: String?,
        val tips: String? = null,
        val addressError: Throwable? = null,
    )

    data class LineLockInfoUiState(
        val lockedAmount: String,
        val transactions: List<LineLockInfo>?
    )

    data class LineLockInfo(
        val value: String,
        val days: Int,
        val address: String,
        /** When set (unlock records page), shown instead of month count. */
        val unlockDateText: String? = null,
        /** Full transaction hash for unlock records; used for display. */
        val transactionId: String? = null,
        /** Block explorer URL for the unlock transaction. */
        val explorerUrl: String? = null,
    )
}