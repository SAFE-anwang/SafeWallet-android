package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import android.os.Parcelable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.entities.Address
import io.horizontalsystems.bankwallet.entities.toWalletKit
import io.horizontalsystems.bankwallet.modules.safe4.src20.approve.SRC20ApproveManager
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.ethereumkit.core.toHexString
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.HSCaution
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.isNative
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.amount.AmountValidator
import io.horizontalsystems.walletkit.modules.amount.SendAmountService
import io.horizontalsystems.walletkit.modules.send.evm.SendEvmAddressService
import io.horizontalsystems.walletkit.modules.xrate.XRateService
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.RawValue
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

object SRC20LinearLockModule {

    class TokenListFactory(val safe4Wallet: Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SRC20LinearLockTokenListViewModel(safe4Wallet) as T
        }
    }

    class LockFactory(val tokenWallet: Wallet, val safe4Wallet: Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val adapter = (App.adapterManager.getAdapterForWallet(tokenWallet) as? ISendEthereumAdapter)
                ?: (App.adapterManager.getAdapterForWallet(safe4Wallet) as? ISendEthereumAdapter)
                ?: throw IllegalArgumentException("SendEthereumAdapter is null")
            val amountValidator = AmountValidator()
            val decimals = tokenWallet.token.decimals
            val available = App.adapterManager.getBalanceAdapterForWallet(tokenWallet)
                ?.balanceData?.available
                ?.setScale(decimals, RoundingMode.DOWN)
                ?: BigDecimal.ZERO
            val amountService = SendAmountService(
                amountValidator,
                tokenWallet.token.coin.code,
                available,
                tokenWallet.token.type.isNative
            )
            val addressService = SendEvmAddressService()
            addressService.setAddress(Address(adapter.evmKitWrapper.evmKit.receiveAddress.hex).toWalletKit())
            val rpc = adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
            val privateKey = adapter.evmKitWrapper.signer?.privateKey?.toHexString()
            val approveManager = SRC20ApproveManager(
                adapter.evmKitWrapper.evmKit,
                privateKey,
                adapter.evmKitWrapper.evmKit.receiveAddress.hex,
                tokenWallet.token.type.let {
                    (it as? io.horizontalsystems.marketkit.models.TokenType.Eip20)?.address
                        ?: throw IllegalArgumentException("Not SRC20")
                }
            )
            return SRC20LinearLockSendViewModel(
                tokenWallet = tokenWallet,
                amountService = amountService,
                addressService = addressService,
                ethereumKit = adapter.evmKitWrapper.evmKit,
                coinMaxAllowedDecimals = decimals,
                xRateService = XRateService(App.marketKit, App.currencyManager.baseCurrency),
                rpcBlockchainSafe4 = rpc,
                approveManager = approveManager,
                connectivityManager = App.connectivityManager,
            ) as T
        }
    }

    class RecordsFactory(val safe4Wallet: Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val adapter = (App.adapterManager.getAdapterForWallet(safe4Wallet) as? ISendEthereumAdapter)
                ?: throw IllegalArgumentException("SendEthereumAdapter is null")
            val rpc = adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
            return SRC20LinearLockRecordsViewModel(safe4Wallet, adapter.evmKitWrapper, rpc) as T
        }
    }

    class WithdrawFactory(val safe4Wallet: Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val adapter = (App.adapterManager.getAdapterForWallet(safe4Wallet) as? ISendEthereumAdapter)
                ?: throw IllegalStateException("SAFE4 adapter not ready")
            val rpc = adapter.evmKitWrapper.evmKit.blockchain as? RpcBlockchainSafe4
                ?: throw IllegalStateException("SAFE4 RPC not ready")
            return SRC20LinearLockWithdrawViewModel(safe4Wallet, adapter.evmKitWrapper, rpc) as T
        }
    }

    @Parcelize
    data class Input(
        val safe4Wallet: @RawValue Wallet,
        val tokenWallet: @RawValue Wallet? = null,
    ) : Parcelable

    data class LockUiState(
        val sendEnable: Boolean,
        val availableBalance: BigDecimal,
        val amountCaution: HSCaution?,
        val fiatMaxAllowedDecimals: Int,
        val times: String?,
        val intervalMonth: String?,
        val tips: String? = null,
        val addressError: Throwable? = null,
        val needApprove: Boolean = false,
        val canApprove: Boolean = false,
        val approveHint: Int = R.string.Button_Approve,
        val approveError: String? = null,
    )

    data class TokenItem(
        val wallet: Wallet,
        val balance: BigDecimal,
        val contract: String,
    )

    data class RecordItem(
        val id: String,
        val contract: String,
        val symbol: String,
        val amount: BigInteger,
        val amountText: String,
        val lockDay: Int,
        val unlockHeight: Long,
        val withdrawEnable: Boolean,
        val checked: Boolean = false,
    )
}
