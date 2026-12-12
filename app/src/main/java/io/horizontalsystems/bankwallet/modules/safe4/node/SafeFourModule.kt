package io.horizontalsystems.bankwallet.modules.safe4.node
import io.horizontalsystems.walletkit.core.getEvmKitManager

import android.os.Parcelable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.bankwallet.entities.toWalletKit
import io.horizontalsystems.bankwallet.modules.safe4.SafeFourProvider
import io.horizontalsystems.bankwallet.modules.safe4.node.addlockday.AddLockDayViewModel
import io.horizontalsystems.walletkit.modules.send.evm.SendEvmAddressService
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.ethereumkit.core.toHexString
import io.horizontalsystems.ethereumkit.models.Address
import io.horizontalsystems.marketkit.models.BlockchainType
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.RawValue
import java.math.BigInteger
import io.horizontalsystems.walletkit.modules.safe4.node.NodeIncentivePlan

class SafeFourModule {

    class Factory(val address: Address, val nodeType: Int, val title: String, val wallet: @RawValue Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val adapter = (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter) ?: throw IllegalArgumentException("SendEthereumAdapter is null")
            val rpcBlockchainSafe4 = adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
            val service = SafeFourNodeService(NodeType.getType(nodeType), rpcBlockchainSafe4, address)
            val isSuperNode = nodeType == NodeType.SuperNode.ordinal
            return SafeFourNodeViewModel(wallet, title, service, isSuperNode, adapter.evmKitWrapper.evmKit) as T
        }
    }


    class FactoryEdit(
            private val wallet: @RawValue Wallet,
            private val nodeType: Int,
            private val name: String,
            private val enode: String,
            private val address: String,
            private val desc: String,
            private val nodeId: Int,
            private val incentivePlan: NodeIncentivePlan,
    ) : ViewModelProvider.Factory {
        val adapter = (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter) ?: throw IllegalArgumentException("SendEthereumAdapter is null")

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val evmKitWrapper =App.evmBlockchainManager.getEvmKitManager(BlockchainType.SafeFour).getEvmKitWrapper(
                    wallet.account,
                    BlockchainType.SafeFour
            )
            val rpcBlockchainSafe4 = adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4
            val isSuperNode = nodeType == NodeType.SuperNode.ordinal

            val addressService = SendEvmAddressService()
            addressService.setAddress(io.horizontalsystems.bankwallet.entities.Address(adapter.evmKitWrapper.evmKit.receiveAddress.hex).toWalletKit())
            return SafeFourNodeEditViewModel(
                wallet,
                isSuperNode,
                name,
                address,
                enode,
                desc,
                nodeId,
                incentivePlan,
                rpcBlockchainSafe4,
                addressService,
                evmKitWrapper.signer!!.privateKey.toHexString(),
                evmKitWrapper.evmKit.receiveAddress.hex
            ) as T
        }
    }



    class FactoryAddLockDay(
            private val wallet: @RawValue Wallet,
            private val lockId: List<Long>
    ) : ViewModelProvider.Factory {
        val adapter = (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter) ?: throw IllegalArgumentException("SendEthereumAdapter is null")

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val evmKitWrapper =App.evmBlockchainManager.getEvmKitManager(BlockchainType.SafeFour).getEvmKitWrapper(
                    wallet.account,
                    BlockchainType.SafeFour
            )
            val rpcBlockchainSafe4 = adapter.evmKitWrapper.evmKit.blockchain as RpcBlockchainSafe4

            return AddLockDayViewModel(
                    lockId,
                    rpcBlockchainSafe4,
                    evmKitWrapper.signer!!.privateKey.toHexString()
            ) as T
        }
    }

    data class AddLockDayUiState(
          val maxLockDay: Int,
          val addEnable: Boolean = false,
          val recordList: List<AddLockRecordInfo> = listOf(),
          val error: Int? = null,
          val errorMaxDay: Int? = null,
          val showConfirmationDialog: Boolean = false
    )

    data class AddLockRecordInfo(
            val recordId: Long,
            val lockedDay: Int,
            val maxLockDay: Int,
            val lockedAmount: String,
            val enable: Boolean = false,
    )

    data class SafeFourNodeUiState(
            val title: String,
            val nodeList: List<NodeViewItem>?,
            val mineList: List<NodeViewItem>?,
            val crowdfundingList: List<NodeViewItem>? = null,
            val isRegisterNode: Pair<Boolean, Boolean> = Pair(false, false),
            /** 全量节点列表是否仍在首次同步（同步中勿显示「未创建」空态） */
            val isNodeListSyncing: Boolean = true,
            /** 「我的节点」是否仍在首次同步 */
            val isMineListSyncing: Boolean = true,
    )

    companion object {
        const val Title_Key = "title"
        const val Node_Type = "nodeType"
    }

    @Parcelize
    data class Input(
            val titleRes: Int,
            val nodeType: Int,
            val wallet: @RawValue Wallet
    ): Parcelable {

    }

    @Parcelize
    data class AddLockDayInput(
            val lockId: List<Long>,
            val wallet: @RawValue Wallet
    ): Parcelable {

    }

    @Parcelize
    data class CreateInput(
            val wallet: @RawValue Wallet,
            val isSuper: Boolean
    ): Parcelable {

    }

    @Parcelize
    data class LineLockInput(
            val wallet: @RawValue Wallet,
            val showUnlockedOnly: Boolean = false,
    ): Parcelable

}