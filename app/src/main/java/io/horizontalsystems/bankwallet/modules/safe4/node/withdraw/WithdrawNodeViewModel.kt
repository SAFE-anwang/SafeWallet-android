package io.horizontalsystems.bankwallet.modules.safe4.node.withdraw

import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.managers.ConnectivityManager
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.walletkit.modules.safe4.node.NodeInfo
import io.horizontalsystems.bankwallet.modules.safe4.node.SafeFourNodeService
import io.horizontalsystems.bankwallet.modules.send.SendResult
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.ethereumkit.core.EthereumKit
import io.horizontalsystems.ethereumkit.models.Address
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class WithdrawNodeViewModel(
    val evmKit: EthereumKit,
    val isSuperNode: Boolean,
    val service: WithdrawService,
    val nodeService: SafeFourNodeService,
    private val connectivityManager: ConnectivityManager
): ViewModelUiState<WithdrawModule.WithDrawNodeUiState>() {


    private val disposables = CompositeDisposable()
    private var nodeInfo: NodeInfo? = null
    private var withdrawList:MutableList<WithdrawModule.WithDrawInfo>? = null

    private var showConfirmationDialog = false

    private var isWithdrawing = AtomicBoolean(false)
    private val _sendResult = MutableStateFlow<SendResult?>(null)
    val sendResultFlow = _sendResult.asStateFlow()
    var sendResult: SendResult?
        get() = _sendResult.value
        set(value) { _sendResult.value = value }

    override fun createState(): WithdrawModule.WithDrawNodeUiState {
        return getUiState()
    }

    private fun getUiState(): WithdrawModule.WithDrawNodeUiState {
        val list = withdrawList?.toList()
        return WithdrawModule.WithDrawNodeUiState(
            list,
            list?.filter { it.checked }?.isNotEmpty() ?: false,
            showConfirmationDialog
        )

    }

    init {
        /*service.itemsObservable
            .subscribeIO {
                val withDrawInfo = nodeInfo!!.founders.filter { it.addr.hex == evmKit.receiveAddress.hex }
                    .map {
                        WithdrawModule.WithDrawInfo(
                            it.lockID,
                            it.height,
                            NodeCovertFactory.formatSafe(it.amount),
                            it.addr.hex,
                            it.height > (evmKit.lastBlockHeight ?: 0L)
                        )
                    }
                if (withdrawList == null) {
                    withdrawList = mutableListOf()
                }
                withdrawList?.addAll(withDrawInfo)
                emitState()
            }.let {
                disposables.add(it)
            }*/
        nodeService.mineNodeItemsObservable
            .subscribeIO {
                if (withdrawList == null) {
                    withdrawList = mutableListOf()
                }
                it.forEach { nodeInfo ->
                    val list = nodeInfo.founders.filter { it.addr.hex == evmKit.receiveAddress.hex } .map {
                        WithdrawModule.WithDrawInfo(
                            it.lockID,
                            it.height,
                            null,
                            NodeCovertFactory.formatSafe(it.amount),
                            nodeInfo.addr,
                            it.height > (evmKit.lastBlockHeight ?: 0L)
                        )
                    }
                    withdrawList?.addAll(list)
                }
                emitState()
            }.let {
                disposables.add(it)
            }
        start()
    }

    fun start() {
        viewModelScope.launch(Dispatchers.Default) {
//            service.getNodeInfo(isSuperNode)
            nodeService.loadItemsMine(0)
        }
    }

    fun check(lockId: Long) {
        withdrawList?.forEach {
            if (it.id == lockId) {
                it.checked = !it.checked
            }
        }
        emitState()
    }

    fun selectAll(select: Boolean) {
        withdrawList?.forEach {
            it.checked = select
        }
        emitState()
    }

    fun closeDialog() {
        showConfirmationDialog = false
        emitState()
    }

    fun hasConnection(): Boolean {
        return connectivityManager.isConnected
    }

    fun showConfirmation() {
        if (isWithdrawing.get())	return
        showConfirmationDialog = true
        emitState()
    }

    fun withdraw() {
        closeDialog()
        sendResult = SendResult.Sending
        viewModelScope.launch(Dispatchers.IO) {
            withdrawList?.let { list ->
                val checkedList = list.filter { it.checked }.map { it.id }
                try {
                    service.withdraw(checkedList).blockingGet()
                    sendResult = SendResult.Sent()
                    withdrawList = withdrawList?.filter { !it.checked } as MutableList<WithdrawModule.WithDrawInfo>?
                    emitState()
                } catch (e: Exception) {
                    sendResult = SendResult.Failed(NodeCovertFactory.createCaution(e))
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        disposables.clear()
    }
}

