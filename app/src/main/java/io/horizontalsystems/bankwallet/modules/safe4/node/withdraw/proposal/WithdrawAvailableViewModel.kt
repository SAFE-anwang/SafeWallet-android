package io.horizontalsystems.bankwallet.modules.safe4.node.withdraw.proposal

import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.managers.ConnectivityManager
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.walletkit.modules.safe4.node.NodeInfo
import io.horizontalsystems.bankwallet.modules.safe4.node.proposal.RewardInfo
import io.horizontalsystems.bankwallet.modules.safe4.node.proposal.SafeFourProposalService
import io.horizontalsystems.bankwallet.modules.safe4.node.vote.SafeFourLockedVoteService
import io.horizontalsystems.bankwallet.modules.safe4.node.withdraw.WithdrawModule
import io.horizontalsystems.bankwallet.modules.safe4.node.withdraw.WithdrawService
import io.horizontalsystems.bankwallet.modules.send.SendResult
import io.horizontalsystems.ethereumkit.models.Address
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class WithdrawAvailableViewModel(
    val address: Address,
    val service: WithdrawService,
    val proposalService: SafeFourProposalService,
    private val connectivityManager: ConnectivityManager
): ViewModelUiState<WithdrawModule.WithDrawNodeUiState>() {


    private val disposables = CompositeDisposable()
    private var withdrawList : List<WithdrawModule.WithDrawInfo>? = null
    private var rewardsId : MutableList<RewardInfo> = mutableListOf()

    private var showConfirmationDialog = false

    private var isWithdrawing = AtomicBoolean(false)
    private val _sendResult = MutableStateFlow<SendResult?>(null)
    val sendResultFlow = _sendResult.asStateFlow()
    var sendResult: SendResult?
        get() = _sendResult.value
        set(value) { _sendResult.value = value }

    init {
        start()
    }

    override fun createState(): WithdrawModule.WithDrawNodeUiState {
        return getUiState()
    }

    private fun getUiState(): WithdrawModule.WithDrawNodeUiState {
        val list = withdrawList
        return WithdrawModule.WithDrawNodeUiState(
            list,
            list?.filter { it.checked }?.isNotEmpty() ?: false,
            showConfirmationDialog
        )
    }

    init {
        proposalService.mineItemsObservable
            .subscribeIO {
                val list = mutableListOf<WithdrawModule.WithDrawInfo>()
                it.forEach {
                    if (it.rewordsIds.size > 0) {
                        rewardsId.addAll(it.rewordsIds)
                        for (i in 0 until it.rewordsIds.size) {
                            list.add(
                                WithdrawModule.WithDrawInfo(
                                    it.rewordsIds[i].id,
                                    it.rewordsIds[i].unlockHeight,
                                    null,
                                    NodeCovertFactory.formatSafe(it.payAmount.divide(it.payTimes.toBigInteger())),
                                    it.creator,
                                    true
                                )
                            )
                        }
                    }
                }
                withdrawList = list
                emitState()
            }.let {
                disposables.add(it)
            }
        start()
    }

    fun start() {
        viewModelScope.launch(Dispatchers.IO) {
            proposalService.loadMineItems()
        }
    }

    fun onBottomReached() {
    }

    fun check(lockId: Long) {
        withdrawList?.forEach {
            if (it.id == lockId) {
                it.checked = !it.checked
            }
        }
        emitState()
    }

    fun hasConnection(): Boolean {
        return connectivityManager.isConnected
    }

    fun closeDialog() {
        showConfirmationDialog = false
        emitState()
    }

    fun showConfirmation() {
        if (isWithdrawing.get())	return
        showConfirmationDialog = true
        emitState()
    }

    fun withdraw() {
        closeDialog()
        viewModelScope.launch(Dispatchers.IO) {
            withdrawList?.let { list ->
                val checkedList = list.filter { it.checked }.map { it.id }
                try {
                    service.withdraw(checkedList).blockingGet()
                    sendResult = SendResult.Sent()
                    withdrawList = list.filter { !it.checked }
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

