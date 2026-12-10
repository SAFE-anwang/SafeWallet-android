package io.horizontalsystems.bankwallet.modules.safe4.node.withdraw.vote

import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.managers.ConnectivityManager
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordInfoRepository
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordManager
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.walletkit.modules.safe4.node.NodeInfo
import io.horizontalsystems.bankwallet.modules.safe4.node.vote.SafeFourLockedVoteService
import io.horizontalsystems.bankwallet.modules.safe4.node.withdraw.WithdrawModule
import io.horizontalsystems.bankwallet.modules.safe4.node.withdraw.WithdrawService
import io.horizontalsystems.bankwallet.modules.send.SendResult
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.ethereumkit.core.EthereumKit
import io.horizontalsystems.ethereumkit.models.Address
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class WithdrawVoteViewModel(
    val evmKit: EthereumKit,
    val service: WithdrawService,
    private val repository: LockRecordInfoRepository,
    val lockedVoteService: SafeFourLockedVoteService,
    private val connectivityManager: ConnectivityManager
): ViewModelUiState<WithdrawModule.WithDrawNodeUiState>() {


    private val disposables = CompositeDisposable()
    private var nodeInfo: NodeInfo? = null
    private var withdrawList : MutableList<WithdrawModule.WithDrawInfo>? = null

    private var showConfirmationDialog = false

    private var isWithdrawing = AtomicBoolean(false)
    // 已提交提现但链上尚未确认的记录 id，用于过滤 DB 中的陈旧数据
    private val pendingRemovalIds = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    private val _sendResult = MutableStateFlow<SendResult?>(null)
    val sendResultFlow = _sendResult.asStateFlow()
    var sendResult: SendResult?
        get() = _sendResult.value
        set(value) { _sendResult.value = value }


    var lockRecordTotal = 0
    var offset = 0
    var page = 0
    val limit = 20
    private val loading = AtomicBoolean(false)
    var canWithdrawAll = false

    override fun createState(): WithdrawModule.WithDrawNodeUiState {
        return getUiState()
    }

    private fun getUiState(): WithdrawModule.WithDrawNodeUiState {
        val list = withdrawList?.toList()
        return WithdrawModule.WithDrawNodeUiState(
            list?.sortedBy { !it.enable },
            list?.filter { it.checked }?.isNotEmpty() ?: false,
            showConfirmationDialog,
            canWithdrawAll
        )
    }

    init {
        /*lockedVoteService.itemsObservableLocked
            .subscribeIO {
                withdrawList =
                    it.map {
                        WithdrawModule.WithDrawInfo(it.lockId, it.unlockHeight.toLong(),
                            it.releaseHeight.toLong(),
                            NodeCovertFactory.formatSafe(it.lockValue),  it.address, it.enable)
                    }.filter { it.enable }
                emitState()
            }.let {
                disposables.add(it)
            }*/

        viewModelScope.launch(Dispatchers.IO) {
            LockRecordManager.refreshTrigger.collect {
                // 网络或钱包切换时，清空缓存强制全量刷新
                withdrawList = null
                page = 0
                lockRecordTotal = 0
                getTotal()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            LockRecordManager.recordState.drop(1).collect {
                getTotal()
            }
        }
        start()
    }


    private fun getTotal() {
        val old = lockRecordTotal
        // 清理已被 DB 确认移除的 pending id
        if (pendingRemovalIds.isNotEmpty()) {
            val dbIds = repository.getEnableReleaseVoteRecordIds(
                evmKit.receiveAddress.hex, evmKit.lastBlockHeight ?: 0
            )?.toSet() ?: emptySet()
            pendingRemovalIds.removeAll { it !in dbIds }
        }
        lockRecordTotal = (repository.getEnableReleaseVoteTotal(evmKit.receiveAddress.hex, evmKit.lastBlockHeight?: 0L) - pendingRemovalIds.size).coerceAtLeast(0)
        val loaded = withdrawList?.size ?: 0
        android.util.Log.d("LockedInfoViewModel", "vote total=$lockRecordTotal, old=$old, loaded=$loaded, page=$page")
        if (lockRecordTotal == 0) {
            initIfNeed()
            withdrawList?.clear()
            page = 0
            emitState()
            return
        }
        // 同步刷新时不要清空已加载分页；总数增加时整表重载，避免漏掉后写入的投票锁仓
        if (lockRecordTotal > old || lockRecordTotal > loaded) {
            rematerializeFromDb()
        } else if (page == 0) {
            getData()
        } else {
            emitState()
        }
    }

    private fun rematerializeFromDb() {
        loading.set(false)
        page = 0
        withdrawList = mutableListOf()
        var guard = 0
        val maxPages = ((lockRecordTotal + limit - 1) / limit).coerceAtLeast(1).coerceAtMost(100)
        while (guard < maxPages && (withdrawList?.size ?: 0) < lockRecordTotal) {
            val before = withdrawList?.size ?: 0
            getData()
            if ((withdrawList?.size ?: 0) <= before) break
            guard++
        }
    }

    fun start() {
        viewModelScope.launch(Dispatchers.IO) {
            getTotal()
            getData()
            service.updateLockedInfo()
        }
        checkWithdrawAllState()
    }

    private fun getData() {
        if (loading.get())  return
        if (lockRecordTotal == 0 || lockRecordTotal == (withdrawList?.size ?: 0)) {
            android.util.Log.d("LockedInfoViewModel", "getData skip: lockRecordTotal=$lockRecordTotal, size=${(withdrawList?.size ?: 0)}")
            return
        }
        loading.set(true)
        try {
            offset = page * limit
            val records = repository.getEnableReleaseVotedRecordsPaged(evmKit.receiveAddress.hex, evmKit.lastBlockHeight?: 0L, limit, offset)
                .filter { it.id != 0L && it.id !in pendingRemovalIds }
            android.util.Log.d("LockedInfoViewModel", "get cache data: page=$page, offset=$offset, result=${records.map { it.id }}")
            if (records.isNotEmpty()) {
                val currentHeight = evmKit.lastBlockHeight ?: 0L
                val lockInfo = records.map {
                    val releaseHeight = it.releaseHeight ?: 0L
                    WithdrawModule.WithDrawInfo(
                        it.id,
                        it.unlockHeight,
                        it.releaseHeight,
                        NodeCovertFactory.formatSafe(it.value),
                        it.address,
                        // 可提现：释放高度已到达；列表本身仍展示未到期记录（与 safewallet3 一致）
                        releaseHeight > 0L && releaseHeight <= currentHeight
                    )
                }
                initIfNeed()
                // 按 id 去重，防止重组触发的重复加载导致列表重复
                val existingIds = withdrawList?.mapTo(HashSet()) { it.id } ?: hashSetOf()
                val newItems = lockInfo.filter { existingIds.add(it.id) }
                withdrawList?.addAll(newItems)
            }
            if (records.isNotEmpty() && records.size == limit && lockRecordTotal > (withdrawList?.size ?: 0)) {
                page ++
            }
            emitState()
        } catch (e: Exception) {
            android.util.Log.e("LockedInfoViewModel", "get record error=$e")
        } finally {
            loading.set(false)
        }
    }

    private fun initIfNeed() {
        if (withdrawList == null) {
            withdrawList = mutableListOf()
        }
    }

    fun checkWithdrawAllState() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val allRecordTotal = service.getRecordTotal()
                val localRecordTotal = repository.getTotal(evmKit.receiveAddress.hex)
                canWithdrawAll = localRecordTotal >= allRecordTotal && repository.getEnableReleaseVoteTotal(evmKit.receiveAddress.hex, evmKit.lastBlockHeight ?: 0) > 0
                emitState()
            } catch (e: Exception) {
                android.util.Log.e("LockedInfoViewModel", "checkWithdraw all state error=$e")
            }
        }
    }

    fun onBottomReached() {
        /*viewModelScope.launch(Dispatchers.IO) {
            lockedVoteService.loadNext()
        }*/
        viewModelScope.launch(Dispatchers.IO) {
            lockRecordTotal = repository.getEnableReleaseVoteTotal(evmKit.receiveAddress.hex, evmKit.lastBlockHeight?: 0L)
            if (lockRecordTotal != (withdrawList?.size ?: 0)) {
                getData()
            }

        }
    }

    fun check(lockId: Long) {
        withdrawList = withdrawList?.map {
            it.copy(
                checked = if (it.id == lockId) !it.checked else it.checked
            )
        } as MutableList<WithdrawModule.WithDrawInfo>?
        emitState()
    }

    fun selectAll(select: Boolean) {
        withdrawList?.forEach {
            if (it.enable) {
                it.checked = select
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
        if (isWithdrawing.getAndSet(true)) return
        sendResult = SendResult.Sending
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val list = withdrawList ?: return@launch
                val checkedList = list.filter { it.checked && it.enable }.map { it.id }
                if (checkedList.isEmpty()) {
                    throw IllegalStateException("No releasable lock selected")
                }
                service.removeVoteOrApproval(checkedList).blockingGet()
                pendingRemovalIds.addAll(checkedList)
                withdrawList = list.filter { it.id !in checkedList } as MutableList
                emitState()
                LockRecordManager.updateVoteStatus(withRetry = true)
                sendResult = SendResult.Sent()
            } catch (e: Exception) {
                Log.e("withdraw", "release withdraw error=$e")
                sendResult = SendResult.Failed(NodeCovertFactory.createCaution(e))
            } finally {
                isWithdrawing.set(false)
            }
        }
    }


    fun withdrawAllEnable() {
        closeDialog()
        if (isWithdrawing.getAndSet(true)) return
        sendResult = SendResult.Sending
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ids = repository.getEnableReleaseVoteRecordIds(
                    evmKit.receiveAddress.hex,
                    evmKit.lastBlockHeight ?: 0
                )
                if (ids.isNullOrEmpty()) {
                    throw IllegalStateException("No releasable vote locks")
                }
                service.removeVoteOrApproval(ids).blockingGet()
                pendingRemovalIds.addAll(ids)
                withdrawList?.clear()
                emitState()
                LockRecordManager.updateVoteStatus(withRetry = true)
                sendResult = SendResult.Sent()
            } catch (e: Exception) {
                Log.e("LockedInfoViewModel", "withdraw all record error=$e")
                sendResult = SendResult.Failed(NodeCovertFactory.createCaution(e))
            } finally {
                isWithdrawing.set(false)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        disposables.clear()
    }
}

