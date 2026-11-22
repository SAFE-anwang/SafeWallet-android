package io.horizontalsystems.bankwallet.modules.safe4.node.safe3

import android.os.Parcelable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.anwang.types.safe3.AvailableSafe3Info
import com.anwang.types.safe3.LockedSafe3Info
import io.horizontalsystems.bankwallet.core.redeemStorage
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ISendBitcoinAdapter
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.adapters.BitcoinBaseAdapter
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.bankwallet.modules.safe4.node.confirmation.SafeFourConfirmationModule
import io.horizontalsystems.walletkit.modules.send.bitcoin.SendBitcoinAddressService
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.RawValue
import java.math.BigInteger

object RedeemSafe3Module {

	class Factory(val wallet: Wallet) : ViewModelProvider.Factory {

		val adapterEvm = (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter) ?: throw IllegalArgumentException("SendEthereumAdapter is null")
		@Suppress("UNCHECKED_CAST")
		override fun <T : ViewModel> create(modelClass: Class<T>): T {
			return when (modelClass) {
				RedeemSafe3ViewModel::class.java -> {
					val rpcBlockchainSafe4 = adapterEvm.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
					RedeemSafe3ViewModel(wallet, rpcBlockchainSafe4, adapterEvm.evmKitWrapper) as T
				}

				RedeemSafe3SelectViewModel::class.java -> {
					RedeemSafe3SelectViewModel() as T
				}
				else -> throw IllegalArgumentException()
			}

		}
	}

	class Factory2(val wallet: Wallet, val safe3Wallet: @RawValue Wallet) : ViewModelProvider.Factory {

		val adapter =
				(App.adapterManager.getAdapterForWallet(safe3Wallet) as? ISendBitcoinAdapter) ?: throw IllegalStateException("SendBitcoinAdapter is null")

		val baseAdapter =
				(App.adapterManager.getAdapterForWallet(safe3Wallet) as? BitcoinBaseAdapter) ?: throw IllegalStateException("SendBitcoinAdapter is null")

		val adapterEvm = (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter) ?: throw IllegalArgumentException("SendEthereumAdapter is null")
		@Suppress("UNCHECKED_CAST")
		override fun <T : ViewModel> create(modelClass: Class<T>): T {
			return when (modelClass) {
				RedeemSafe3LocalViewModel::class.java -> {
					val rpcBlockchainSafe4 = adapterEvm.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
					RedeemSafe3LocalViewModel(wallet, safe3Wallet, rpcBlockchainSafe4, adapterEvm.evmKitWrapper, baseAdapter.kit.bitcoinCore, App.redeemStorage) as T
				}
				else -> throw IllegalArgumentException()
			}

		}
	}

	class Factory3(val safe4Wallet: Wallet?) : ViewModelProvider.Factory {

		val adapter =
				(safe4Wallet?.let { App.adapterManager.getAdapterForWallet<ISendEthereumAdapter>(it) } as? ISendEthereumAdapter)


		@Suppress("UNCHECKED_CAST")
		override fun <T : ViewModel> create(modelClass: Class<T>): T {
			return when (modelClass) {
				GetSafe3TestCoinViewModel::class.java -> {
					GetSafe3TestCoinViewModel(safe4Wallet, adapter?.evmKitWrapper?.evmKit?.receiveAddress?.hex) as T
				}
				else -> throw IllegalArgumentException()
			}

		}
	}

	data class RedeemSafe3UiState(
			val step: Int,
			val safe3Balance: String,
			val safe3LockBalance: String,
			val safe3PettyLockBalance: String,
			val privateKeyError: Boolean,
			val existAvailable: Boolean,
			val existLocked: Boolean,
			val existPettyLocked: Boolean,
			val canRedeem: Boolean,
			val safe4address: List<ReceiveAddress>,
			val safe3LockNum: Int = 0,
			val masterNodeLock: String? = null
	)

	data class ReceiveAddress(
		val id: Int,
		val title: String,
		val address: String,
		val selected: Boolean
	)

	data class RedeemSafe3LocalUiState(
			val step: Int,
			val syncing: Boolean,
			val canRedeem: Boolean,
			val safe4address: String,
			val list: List<Safe3LocalItemView>,
			val isRedeemSuccess: Boolean,
			val showConfirmationDialog: Boolean = false,
			val balance: String? = null,
			val redeemableBalance: String,
			val locked: String? = null,
			val redeemableLocked: String
	)

	data class RedeemSafe3SelectUiState(
			val syncing: Boolean
	)


	data class Safe3LocalItemView(
			val address: String,
			val safe3Balance: String,
			val safe3LockBalance: String,
			val masterNodeLock: String?,
			val existAvailable: Boolean,
			val existLocked: Boolean,
			val existMasterNode: Boolean,
			val existPettyLocked: Boolean,
			val safe3LockNum: Int,
			val safe3PettyBalance: String
	)


	data class Safe3LocalInfo(
			val address: String,
			val safe3Balance: BigInteger,
			val safe3LockBalance: BigInteger,
			val existAvailable: Boolean,
			val existLocked: Boolean,
			val existPettyLocked: Boolean,
			val existMasterNode: Boolean,
			val safe3LockNum: Int = 0,
			val masterNodeLock: BigInteger?,
			val privateKey: BigInteger,
			val redeemable: Boolean = false,
			val safe3PettyLockBalance: BigInteger = BigInteger.ZERO
	)

	data class Safe3LockItemView(
			val safe3Addr: String,
			val amount: String,
			val remainLockHeight: Long,
			val lockDay: Int,
			val isMN: Boolean,
			val safe4Addr: String,
			val redeemHeight: Long,
	)


	@Parcelize
	data class Input(
			val wallet: @RawValue Wallet,
			val safe3Wallet: @RawValue Wallet?
	) : Parcelable {
	}

	@Parcelize
	data class GetTestCoinInput(
			val safe4Wallet: @RawValue Wallet? = null
	) : Parcelable {
	}


	data class GetSafe3TestCoinUiState(
		val enable: Boolean = false,
		val initAddress: String = "",
		val success: Boolean = false,
		val error: String? = null,
		val amount: String? = "",
		val transactionHash: String? = "",
		val dateTimestamp: String? = "0",
		val from: String? = "",
		val nonce: String? = "",
	)
}