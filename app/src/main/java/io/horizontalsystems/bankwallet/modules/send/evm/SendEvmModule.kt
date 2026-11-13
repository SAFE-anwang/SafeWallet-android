package io.horizontalsystems.bankwallet.modules.send.evm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.bankwallet.entities.Address
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.bankwallet.modules.send.evm.confirmation.EvmKitWrapperHoldingViewModel
import io.horizontalsystems.bankwallet.modules.sendevm.SendEvmModule as SendEvmModuleImpl
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter

object SendEvmModule {
    const val walletKey = SendEvmModuleImpl.walletKey
    const val transactionDataKey = SendEvmModuleImpl.transactionDataKey
    const val additionalInfoKey = SendEvmModuleImpl.additionalInfoKey

    typealias TransactionDataParcelable = SendEvmModuleImpl.TransactionDataParcelable

    class Factory(
        @Suppress("UNUSED_PARAMETER") wallet: Wallet,
        @Suppress("UNUSED_PARAMETER") address: Address,
        @Suppress("UNUSED_PARAMETER") includeFee: Boolean,
        private val adapter: ISendEthereumAdapter,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val evmKitWrapper = adapter.evmKitWrapper
            return when (modelClass) {
                EvmKitWrapperHoldingViewModel::class.java -> EvmKitWrapperHoldingViewModel(evmKitWrapper) as T
                else -> throw IllegalArgumentException()
            }
        }
    }
}