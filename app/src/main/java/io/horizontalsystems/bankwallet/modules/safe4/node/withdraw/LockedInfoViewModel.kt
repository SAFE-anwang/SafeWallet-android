package io.horizontalsystems.bankwallet.modules.safe4.node.withdraw

import android.util.Log
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.managers.ConnectivityManager
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.safe4.node.LockRecordInfo
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordInfoRepository
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordManager
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.bankwallet.modules.send.SendResult
import io.horizontalsystems.ethereumkit.core.EthereumKit
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.BigInteger
import java.util.concurrent.atomic.AtomicBoolean

class LockedInfoViewModel(
    val wallet: Wallet,
    val evmKit: EthereumKit,
    val service: WithdrawService,
    private val repository: LockRecordInfoRepository,
    private val connectivityManager: ConnectivityManager
): ViewModelUiState<WithdrawModule.WithDrawLockInfoUiState>() {


    private val disposables = CompositeDisposable()
    private var withdrawList : MutableList<WithdrawModule.WithDrawLockedInfo>? = null
    private var withdrawAvailable : List<WithdrawModule.WithDrawLockedInfo>? = null

    private var showConfirmationDialog = false

    private var isWithdrawing = AtomicBoolean(false)
    private val _sendResult = MutableStateFlow<SendResult?>(null)
    val sendResultFlow = _sendResult.asStateFlow()
    var sendResult: SendResult?
        get() = _sendResult.value
        set(value) { _sendResult.value = value }

    var clickWithdrawInfo: WithdrawModule.WithDrawLockedInfo? = null
    var clickAddLockDayId: Int = 0
    var lockRecordTotal = 0
    var offset = 0
    var page = 0
    val limit = 20
    private val loading = AtomicBoolean(false)

    var canWithdrawAll = false

    override fun createState(): WithdrawModule.WithDrawLockInfoUiState {
        return getUiState()
    }

    private fun getUiState(): WithdrawModule.WithDrawLockInfoUiState {
        val snapshot = withdrawList?.toList()
        Log.d("LockedInfoViewModel", "withdrawList= ${snapshot?.size}, ${withdrawAvailable?.size}")
        val sorted = snapshot?.sortedWith(compareBy<WithdrawModule.WithDrawLockedInfo> { !it.withdrawEnable }.thenBy { it.id })
        return WithdrawModule.WithDrawLockInfoUiState(
            sorted,
            showConfirmationDialog,
            canWithdrawAll
        )
    }

    private fun itemKey(id: Long, type: Int): String = "$id#$type"

    private fun isContain(id: Long, type: Int): Boolean {
        val key = itemKey(id, type)
        if (withdrawList?.any { itemKey(it.id, it.type) == key } == true) return true
        withdrawAvailable?.forEach {
            if (it.id == id && it.type == type) {
                return true
            }
        }
        return false
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            LockRecordManager.refreshTrigger.collect {
                // 网络或钱包切换时，清空缓存强制全量刷新
                withdrawList = null
                withdrawAvailable = null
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
        lockRecordTotal = repository.getTotal(evmKit.receiveAddress.hex)
        val loaded = withdrawList?.size ?: 0
        Log.d("LockedInfoViewModel", "total nun=$lockRecordTotal, old=$old, loaded=$loaded, page=$page")
        if (lockRecordTotal == 0) {
            initIfNeed()
            withdrawList?.clear()
            page = 0
            emitState()
            return
        }
        // type1/2 小额/中额合约常晚于 type0 写入 DB；其 id 较小会排在 ORDER BY id 前面。
        // 若此时 page>0 只 emitState，小额记录会永远卡在已翻过的 offset 里。
        if (lockRecordTotal > old || lockRecordTotal > loaded) {
            rematerializeFromDb()
        } else if (page == 0) {
            getData()
        } else {
            emitState()
        }
//        getWithdrawEnableRecord()
    }

    /**
     * 从第 0 页重载 DB，直到追上当前总数（或页耗尽），保证后到的小额锁仓能进列表。
     */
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
            // 先强制从链上重拉小额/中额（updateLockedInfo 不会拉取新 ID）
            LockRecordManager.resyncSmallLocks()
            getTotal()
            // 与 safewallet3 一致：再拉一页，避免首屏只显示 20 条
            getData()
//            getWithdrawEnableRecord()
            service.updateLockedInfo()
        }
        checkWithdrawAllState()
    }

    private fun initIfNeed() {
        if (withdrawList == null) {
            withdrawList = mutableListOf()
        }
    }

    private fun getWithdrawEnableRecord() {
        if (lockRecordTotal == 0)   return
        try {
            val result = repository.getRecordsForEnableWithdraw(evmKit.receiveAddress.hex,evmKit.lastBlockHeight ?: 0)
//            if (records.isEmpty())  return
            result?.let { records ->
                val lockInfo = records.filter { it.id != 0L } .map {
                    WithdrawModule.WithDrawLockedInfo(it.id,
                        it.unlockHeight,
                        it.releaseHeight,
                        NodeCovertFactory.formatSafe(it.value),
                        it.value,
                        it.address,
                        it.address2,
                        it.frozenAddr,
                        ((it.unlockHeight ?: 0L) > 0L && (it.unlockHeight ?: 0) < (evmKit.lastBlockHeight ?: 0))
                                || ((it.releaseHeight ?: 0) > 0L && (it.releaseHeight ?: 0) < (evmKit.lastBlockHeight ?: 0)),
                        if (it.address2 == service.zeroAddress || it.type > 0) null else (it.unlockHeight ?: 0) > 0L,
                        contract = service.getContract(it.type),
                        type = it.type
                    )
                }
                withdrawAvailable = lockInfo
                emitState()
            }
        } catch (e: Exception) {

        }
    }

    private fun getData() {
        if (loading.get())  return
        Log.d("LockedInfoViewModel", "lockRecordTotal=$lockRecordTotal, size=${(withdrawList?.size ?: 0)}, ${ (withdrawAvailable?.size ?: 0)}, ${evmKit.lastBlockHeight}")
        if (lockRecordTotal == 0 || lockRecordTotal == (withdrawList?.size ?: 0) + (withdrawAvailable?.size ?: 0))   return
        loading.set(true)
        try {
            offset = page * limit
            val records = repository.getRecordsPaged(evmKit.receiveAddress.hex, evmKit.lastBlockHeight?: 0L, limit, offset)
                .filter { it.id != 0L }
            Log.d("LockedInfoViewModel", "get cache data: page=$page, offset=$offset, result=${records.map { it.id }}")
            if (records.isNotEmpty()) {
                val lockInfo = records.map {
                    WithdrawModule.WithDrawLockedInfo(it.id,
                        it.unlockHeight,
                        it.releaseHeight,
                        NodeCovertFactory.formatSafe(it.value),
                        it.value,
                        it.address,
                        it.address2,
                        it.frozenAddr,
                        ((it.unlockHeight ?: 0L) > 0L && ( (it.unlockHeight ?: 0) < (evmKit.lastBlockHeight ?: 0)))
                                || ((it.releaseHeight ?: 0) > 0L && (it.releaseHeight ?: 0) < (evmKit.lastBlockHeight ?: 0))
                                || ((it.unlockHeight ?: 0L) == 0L && (it.releaseHeight ?: 0) < (evmKit.lastBlockHeight ?: 0)),
                        if (it.address == service.zeroAddress || it.type > 0) null else (it.unlockHeight ?: 0) > 0L,
                        service.getContract(it.type),
                        it.type
                    )
                }
                initIfNeed()
                // 按 (id, type/合约) 去重，防止同步刷新重复追加
                val existingKeys = withdrawList
                    ?.mapTo(HashSet()) { itemKey(it.id, it.type) }
                    ?: hashSetOf()
                val newItems = lockInfo.filter { existingKeys.add(itemKey(it.id, it.type)) }
                withdrawList?.addAll(newItems)
            }
            if (records.isNotEmpty() && records.size == limit && lockRecordTotal > (withdrawList?.size ?: 0)) {
                page ++
            }
            emitState()
        } catch (e: Exception) {
            Log.e("LockedInfoViewModel", "get record error=$e")
        } finally {
            loading.set(false)
        }
    }

    fun checkWithdrawAllState() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val allRecordTotal = service.getRecordTotal()
                val localRecordTotal = repository.getTotal(evmKit.receiveAddress.hex)
                canWithdrawAll = localRecordTotal >= allRecordTotal && repository.getWithdrawEnableCount(evmKit.receiveAddress.hex, evmKit.lastBlockHeight ?: 0) > 0
                emitState()
            } catch (e: Exception) {
                Log.e("LockedInfoViewModel", "checkWithdraw all state error=$e")
            }
        }
    }

    fun withdrawAllEnable() {
        closeDialog()
        sendResult = SendResult.Sending
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var ids = repository.getEnableWithdrawIds(
                    evmKit.receiveAddress.hex,
                    evmKit.lastBlockHeight ?: 0,
                    0
                )
                ids?.let {
                    if (it.isNotEmpty()) {
                        service.withdraw(it, 0).blockingGet()
                        repository.delete(it, service.getContract(0))
                    }
                }
                ids = repository.getEnableWithdrawIds(
                    evmKit.receiveAddress.hex,
                    evmKit.lastBlockHeight ?: 0,
                    1
                )
                ids?.let {
                    if (it.isNotEmpty()) {
                        service.withdraw(it, 1).blockingGet()
                        repository.delete(it, service.getContract(1))
                    }
                }
                ids = repository.getEnableWithdrawIds(
                    evmKit.receiveAddress.hex,
                    evmKit.lastBlockHeight ?: 0,
                    2
                )
                ids?.let {
                    if (it.isNotEmpty()) {
                        service.withdraw(it, 2).blockingGet()
                        repository.delete(it, service.getContract(2))
                    }
                }
                sendResult = SendResult.Sent()
            } catch (e: Exception) {
                Log.e("LockedInfoViewModel", "withdraw all record error=$e")
                sendResult = SendResult.Failed(NodeCovertFactory.createCaution(e))
            }
        }
    }

    fun onBottomReached() {
        viewModelScope.launch(Dispatchers.IO) {
            val old = lockRecordTotal
            lockRecordTotal = repository.getTotal(evmKit.receiveAddress.hex)
            val loaded = withdrawList?.size ?: 0
            if (lockRecordTotal > old && lockRecordTotal > loaded) {
                // 翻页过程中小额同步完成：整表重载，避免低 id 落在已翻过的区间
                rematerializeFromDb()
            } else if (lockRecordTotal != loaded) {
                getData()
            }
        }
    }

    private fun queryNeedUpdateRecords() {
        try {
            viewModelScope.launch(Dispatchers.IO) {
                val records = repository.queryNeedUpdateRecords(evmKit.receiveAddress.hex)
                val temp = records.map {
                    val info = service.getRecordInfo(it.id)
                    it.copy(releaseHeight = info.recordInfo?.releaseHeight?.toLong())
                }
                repository.save(temp)
            }
        } catch (e: Exception) {

        }
    }

    fun check(info: WithdrawModule.WithDrawLockedInfo) {
        clickWithdrawInfo = info
    }

    fun addLockDay(lockedId: Int) {
        clickAddLockDayId = lockedId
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
        if (clickWithdrawInfo == null)  return
        sendResult = SendResult.Sending
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if ((clickWithdrawInfo?.releaseHeight ?: 0) > 0) {
                    service.removeVoteOrApproval(
                        listOf(clickWithdrawInfo!!.id)
                    ).blockingGet()
                    LockRecordManager.updateVoteStatus(withRetry = true)

                } else {
                    service.withdraw(
                        listOf(clickWithdrawInfo!!.id),
                        clickWithdrawInfo!!.type
                    ).blockingGet()
                }
                sendResult = SendResult.Sent()
                val isOnlyWithdraw = clickWithdrawInfo!!.unlockHeight == 0L
                if (isOnlyWithdraw) {
                    withdrawList = withdrawList?.filter { it.id != clickWithdrawInfo?.id } as MutableList<WithdrawModule.WithDrawLockedInfo>?

                    clickWithdrawInfo?.let {
                        repository.delete(it.id, it.contract)
                    }

                }
                emitState()
            } catch (e: Exception) {
                sendResult = SendResult.Failed(NodeCovertFactory.createCaution(e))
            }
        }
    }

    fun getType(value: BigInteger): Int {
        val tempValue = NodeCovertFactory.valueConvert(value)
        return if (tempValue >= BigDecimal.valueOf(0.1) && tempValue < BigDecimal.valueOf(1)) {
            2
        } else if (tempValue >= BigDecimal.valueOf(0.01) && tempValue < BigDecimal.valueOf(0.1)) {
            1
        } else {
            0
        }
    }

    fun withdrawEnable(recordInfo: LockRecordInfo): Boolean {
        return (recordInfo.releaseHeight == 0L && (recordInfo.unlockHeight
            ?: 0) < (evmKit.lastBlockHeight
            ?: 0L)) || (recordInfo.unlockHeight == 0L && (recordInfo.releaseHeight
            ?: 0) < (evmKit.lastBlockHeight ?: 0))
    }

    fun addLockEnable(recordInfo: LockRecordInfo): Boolean? {
        return if (recordInfo.address == service.zeroAddress || recordInfo.type > 0) null else (recordInfo.unlockHeight
            ?: 0L) > 0L
    }

    override fun onCleared() {
        super.onCleared()
        disposables.clear()
    }
}

