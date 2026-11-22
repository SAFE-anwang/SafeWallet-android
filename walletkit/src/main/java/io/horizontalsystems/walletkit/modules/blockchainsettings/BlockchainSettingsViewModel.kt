package io.horizontalsystems.walletkit.modules.blockchainsettings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.marketkit.SafeExtend
import io.horizontalsystems.walletkit.core.EvmKitAccess
import io.horizontalsystems.walletkit.core.ILocalStorage
import io.horizontalsystems.walletkit.core.imageUrl
import io.horizontalsystems.walletkit.core.order
import io.horizontalsystems.walletkit.modules.safe4.Safe4TestNetController
import kotlinx.coroutines.launch

class BlockchainSettingsViewModel(
    private val service: BlockchainSettingsService,
    private val localStorage: ILocalStorage,
) : ViewModel() {

    var btcLikeChains by mutableStateOf<List<BlockchainSettingsModule.BlockchainViewItem>>(listOf())
        private set

    var otherChains by mutableStateOf<List<BlockchainSettingsModule.BlockchainViewItem>>(listOf())
        private set

    private var _isSafe4TestNet by mutableStateOf(localStorage.isSafe4TestNet)

    var isSafe4TestNet: Boolean
        get() = _isSafe4TestNet
        set(value) {
            if (_isSafe4TestNet != value) {
                // Cancel in-flight lock sync before switching so old-chain data is not written
                // into the new chain partition.
                Safe4TestNetController.onBeforeSwitch?.invoke()

                localStorage.isSafe4TestNet = value
                SafeExtend.isSafe4TestNet = value
                Safe4TestNetController.applySafe4UsdtForCurrentNetwork()
                EvmKitAccess.resyncSafeFour()
                _isSafe4TestNet = value

                Safe4TestNetController.onAfterSwitch?.invoke()
            }
        }

    init {
        viewModelScope.launch {
            service.blockchainItemsFlow.collect {
                sync(it)
            }
        }

        service.start()
        sync(service.blockchainItems)
    }

    override fun onCleared() {
        service.stop()
    }

    private fun sync(blockchainItems: List<BlockchainSettingsModule.BlockchainItem>) {
        viewModelScope.launch {
            val chainItems = blockchainItems
                .filterIsInstance<BlockchainSettingsModule.BlockchainItem.Chain>()
                .filter { it.btcLike }
                .map { item ->
                    BlockchainSettingsModule.BlockchainViewItem(
                        title = item.blockchain.name,
                        subtitle = item.subtitle,
                        imageUrl = item.blockchain.type.imageUrl,
                        blockchainItem = item
                    )
                }
            btcLikeChains = chainItems.sortedBy { it.blockchainItem.blockchain.type.order }

            otherChains = blockchainItems
                .mapNotNull { item ->
                    when (item) {
                        is BlockchainSettingsModule.BlockchainItem.Evm -> BlockchainSettingsModule.BlockchainViewItem(
                            title = item.blockchain.name,
                            subtitle = item.syncSource.name,
                            imageUrl = item.blockchain.type.imageUrl,
                            blockchainItem = item
                        )
                        is BlockchainSettingsModule.BlockchainItem.Chain -> if (item.btcLike) null else {
                            BlockchainSettingsModule.BlockchainViewItem(
                                title = item.blockchain.name,
                                subtitle = item.subtitle,
                                imageUrl = item.blockchain.type.imageUrl,
                                blockchainItem = item
                            )
                        }

                        else -> null
                    }
                }
        }
    }

}
