package io.horizontalsystems.bankwallet.modules.safe4.src20

import android.os.Parcelable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.UnsupportedException
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.safe4.CustomToken
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.TotalSupply
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.RawValue
import io.horizontalsystems.walletkit.modules.safe4.src20.DeployType

object SRC20Module {

    class Factory(val wallet: Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val adapter =
                (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter)
                    ?: throw IllegalArgumentException("SendEthereumAdapter is null")
            return when(modelClass) {
                SRC20DeployViewModel::class.java -> {

                    val rpcBlockchainSafe4 =
                        adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
                    val service = SRC20Service(DeployType.SRC20, rpcBlockchainSafe4.web3j)
                    SRC20DeployViewModel(service, adapter.evmKitWrapper) as T
                }
                SRC20ManagerViewModel::class.java -> {
                    val rpcBlockchainSafe4 =
                        adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
                    val service = SRC20Service(DeployType.SRC20, rpcBlockchainSafe4.web3j)
                    val tokenService = SyncSafe4TokensService(service, adapter.evmKitWrapper.evmKit)
                    SRC20ManagerViewModel(service, tokenService) as T
                }
                else -> {
                    throw  UnsupportedException(modelClass.name)
                }
            }
        }
    }


    class FactoryEdit(val wallet: Wallet, val token: CustomToken) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val adapter =
                (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter)
                    ?: throw IllegalArgumentException("SendEthereumAdapter is null")
            return when(modelClass) {
                SRC20EditViewModel::class.java -> {
                    val rpcBlockchainSafe4 =
                        adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
                    val service = SRC20Service(token.getDeployType(), rpcBlockchainSafe4.web3j, token.address)

                    SRC20EditViewModel(DeployType.valueOf(token.type), service, adapter.evmKitWrapper) as T
                }
                SRC20PromotionViewModel::class.java -> {
                    val rpcBlockchainSafe4 =
                        adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
                    // Prefer on-chain version (mintable/burnable); API list/token omits type.
                    val deployType = token.getTypeForVersion()
                    val service = SRC20Service(deployType, rpcBlockchainSafe4.web3j, token.address)

                    SRC20PromotionViewModel(deployType, service, adapter.evmKitWrapper, token) as T
                }
                SRC20AdditionalViewModel::class.java -> {
                    val rpcBlockchainSafe4 =
                        adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
                    val service = SRC20Service(token.getDeployType(), rpcBlockchainSafe4.web3j, token.address)

                    SRC20AdditionalViewModel(token.getTypeForVersion(),token.symbol, token.creator,  service, adapter.evmKitWrapper) as T
                }
                SRC20DestroyViewModel::class.java -> {
                    val rpcBlockchainSafe4 =
                        adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
                    val deployType = token.getTypeForVersion()
                    val service = SRC20Service(deployType, rpcBlockchainSafe4.web3j, token.address)
                    // Balance is loaded on-chain in the ViewModel; adapter may be the parent Safe4 wallet.
                    SRC20DestroyViewModel(deployType, token.symbol, token.address, service, adapter.evmKitWrapper) as T
                }
                else -> {
                    throw  UnsupportedException(modelClass.name)
                }
            }
        }
    }


    fun isValidDecimalInput(newInput: String, previousValue: String): Boolean {
        // 允许清空
        if (newInput.isEmpty()) return true

        // 检查是否只包含数字和小数点
        if (!newInput.matches(Regex("^[0-9]*\\.?[0-9]*$"))) {
            return false
        }

        // 检查小数点数量
        val dotCount = newInput.count { it == '.' }
        if (dotCount > 1) return false

        // 分割整数和小数部分
        val parts = newInput.split('.')
        val integerPart = parts[0]
        val decimalPart = if (parts.size > 1) parts[1] else ""

        // 验证整数部分长度（最多20位）
        if (integerPart.isNotEmpty() && integerPart.length > 20) {
            return false
        }

        // 验证小数部分长度（最多8位）
        if (decimalPart.isNotEmpty() && decimalPart.length > 8) {
            return false
        }

        // 防止以0开头的多位整数（可选，根据需求）
        if (integerPart.length > 1 && integerPart.startsWith("0") && !integerPart.startsWith("0.")) {
            return false
        }

        return true
    }

    @Parcelize
    data class Input(
        val wallet: @RawValue Wallet
    ) : Parcelable {
    }

    @Parcelize
    data class InputEdit(
        val wallet: @RawValue Wallet,
        val customToken: CustomToken
    ) : Parcelable {
    }

}


data class DeployUiState(
    val type: DeployType,
    val deplopDesc: Int,
    val proceedEnabled: Boolean,
    val showConfirmationDialog: Boolean,
)


data class DeployManagerUiState(
    val list: List<MangerItem>? = null,
)

data class DeployEditUIState(
    val orgName: String? = null,
    val whitePaperUrl: String? = null,
    val officialUrl: String? = null,
    val description: String? = null,
    val canUpdate: Boolean,
    val showConfirmationDialog: Boolean
)

data class DeployPromotionUIState(
    val fee: String? = null,
    val canUpdate: Boolean,
    val showConfirmationDialog: Boolean
)

data class DeployAdditionalUIState(
    val totalSupply: String,
    val balance: String,
    val canUpdate: Boolean,
    val showConfirmationDialog: Boolean
)

data class DeployDestroyUIState(
    val totalSupply: String,
    val balance: String,
    val canUpdate: Boolean,
    val showConfirmationDialog: Boolean
)

data class MangerItem(
    val token: CustomToken,
    val canAdditionalIssuance: Boolean = false,
    val canDestroy: Boolean = false,
)
