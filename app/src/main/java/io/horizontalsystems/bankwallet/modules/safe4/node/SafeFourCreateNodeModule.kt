package io.horizontalsystems.bankwallet.modules.safe4.node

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
import io.horizontalsystems.bankwallet.modules.safe4.node.supernode.SafeFourCreateNodeViewModel
import io.horizontalsystems.walletkit.modules.send.evm.SendEvmAddressService
import io.horizontalsystems.walletkit.modules.xrate.XRateService
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import java.math.BigDecimal
import java.math.RoundingMode

class SafeFourCreateNodeModule {

	class Factory(val wallet: Wallet, val isSuperNode: Boolean) : ViewModelProvider.Factory {
		@Suppress("UNCHECKED_CAST")
		override fun <T : ViewModel> create(modelClass: Class<T>): T {
			val adapter = (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter) ?: throw IllegalArgumentException("SendEthereumAdapter is null")

			val amountValidator = AmountValidator()
			val coinMaxAllowedDecimals = wallet.token.decimals
			val xRateService = XRateService(App.marketKit, App.currencyManager.baseCurrency)

			val amountService = SendAmountService(
					amountValidator,
					wallet.token.coin.code,
					adapter.balanceData.available.setScale(coinMaxAllowedDecimals, RoundingMode.DOWN),
					wallet.token.type.isNative
			)
			val addressService = SendEvmAddressService()
			addressService.setAddress(Address(adapter.evmKitWrapper.evmKit.receiveAddress.hex).toWalletKit())
			val rpcBlockchainSafe4 = adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4

			return SafeFourCreateNodeViewModel(wallet, isSuperNode, amountService, addressService, adapter.evmKitWrapper.evmKit, coinMaxAllowedDecimals, xRateService, rpcBlockchainSafe4) as T
		}
	}

	data class SafeFourCreateNodeUiState(
			val title: Int,
			val addressError: Throwable?,
			val availableBalance: BigDecimal,
			val amountCaution: HSCaution?,
			val canBeSend: Boolean,
			val lockAmount: String,
			val existEnode: Boolean,
			val existNode: Boolean,
			val isFounder: Boolean,
			val isInputCurrentWalletAddress: Boolean
	)

}