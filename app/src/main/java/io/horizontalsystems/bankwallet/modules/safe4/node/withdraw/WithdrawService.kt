package io.horizontalsystems.bankwallet.modules.safe4.node.withdraw

import com.anwang.types.accountmanager.RecordUseInfo
import android.util.Log
import io.horizontalsystems.walletkit.core.Clearable
import io.horizontalsystems.walletkit.core.managers.EvmKitWrapper
import io.horizontalsystems.walletkit.modules.safe4.node.LockRecordInfo
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordInfoRepository
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordManager
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.walletkit.modules.safe4.node.NodeInfo
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.BehaviorSubject
import io.reactivex.subjects.PublishSubject
import java.math.BigInteger
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

class WithdrawService(
    val safe4: RpcBlockchainSafe4,
    val evmKitManager: EvmKitWrapper,
    val type: Int = 0
): Clearable {

    val zeroAddress = "0x0000000000000000000000000000000000000000"

    private val disposables = CompositeDisposable()

    private val itemsSubject = BehaviorSubject.create<NodeInfo>()
    val itemsObservable: Observable<NodeInfo> get() = itemsSubject

    private var loadedPageNumberLocked = 0
    private val loading = AtomicBoolean(false)
    private var allLoaded = AtomicBoolean(false)

    private val lockedIdsItemsLocked = CopyOnWriteArrayList<WithdrawModule.WithDrawLockedInfo>()

    private val itemsSubjectAvailable = PublishSubject.create<List<WithdrawModule.WithDrawLockedInfo>>()
    val itemsObservableAvailable: Observable<List<WithdrawModule.WithDrawLockedInfo>> get() = itemsSubjectAvailable
    var maxNum = -1

    private var repository: LockRecordInfoRepository? = null
    private var cancel = false

    fun getNodeInfo(isSuperNode: Boolean) {
        val nodeInfo = if (isSuperNode) {
            val superNodeInfo = safe4.superNodeInfo(safe4.address.hex)
            NodeCovertFactory.covertSuperNode(superNodeInfo, safe4.address)
        } else {
            val masterNodeInfo = safe4.masterNodeInfo(safe4.address.hex)
            NodeCovertFactory.covertMasterNode(masterNodeInfo, safe4.address)
        }
        itemsSubject.onNext(nodeInfo)
    }

    fun setLockRecordRepository(repository: LockRecordInfoRepository) {
        this.repository = repository
    }

    fun withdraw(lockedId: List<Long>, type: Int = 0): Single<String> {
        require(lockedId.isNotEmpty()) { "withdraw ids empty" }
        var lastHash = "withdraw fail"
        lockedId.chunked(50).forEach { chunk ->
            lastHash = evmKitManager.withdrawByIds(chunk.map { it.toBigInteger() }, type).blockingGet()
            requireTxHash(lastHash, "withdraw")
        }
        return Single.just(lastHash)
    }

    fun removeVoteOrApproval(lockedId: List<Long>): Single<String> {
        require(lockedId.isNotEmpty()) { "release vote ids empty" }
        var lastHash = "withdraw fail"
        lockedId.chunked(50).forEach { chunk ->
            // blockingGet: each chunk must actually send; previous code only kept the last Single
            // and callers never subscribed, relying on Single.just() eager eval (easy to break).
            lastHash = evmKitManager.removeVoteOrApproval(chunk.map { it.toBigInteger() }).blockingGet()
            requireTxHash(lastHash, "removeVoteOrApproval")
        }
        return Single.just(lastHash)
    }

    private fun requireTxHash(hash: String?, action: String) {
        if (hash.isNullOrBlank() || hash == "withdraw fail") {
            throw IllegalStateException("$action failed: ${hash ?: "empty hash"}")
        }
    }


    fun loadLocked(page: Int) {
        if (loading.get() || cancel) return
        loading.set(true)
        var page = page
        if (page == 0) {
            page = (repository?.getRecordNum(getContract(type), evmKitManager.evmKit.receiveAddress.hex) ?: 0) / itemsPerPage
        }
        if (maxNum == -1) {
            try {
                maxNum = safe4.getAccountTotalAmount(safe4.address.hex, type).num.toInt()
            } catch (e: Exception) {
                // 小额/中额合约偶发 RPC 失败时不要把同步钉死；保留 maxNum=-1 以便 resync 重试
                Log.e("WithdrawService", "getAccountTotalAmount type=$type error=$e")
                loading.set(false)
                LockRecordManager.emit()
                return
            }
        }
        Log.d("WithdrawService", "type=$type maxNum=$maxNum page=$page localNum=${repository?.getRecordNum(getContract(type), evmKitManager.evmKit.receiveAddress.hex)}")
        if (maxNum <= 0) {
            allLoaded.set(true)
            loading.set(false)
            itemsSubjectAvailable.onNext(lockedIdsItemsLocked)
            LockRecordManager.emit()
            return
        }
        var itemsCount = page * itemsPerPage
        if (maxNum < itemsCount) itemsCount = maxNum
        if (allLoaded.get()) {
            loading.set(false)
            LockRecordManager.emit()
            return
        }
        val disableSingle =
            safe4.getTotalIDs(type, safe4.address.hex, itemsCount, itemsPerPage)

        disableSingle
            .subscribeOn(Schedulers.io())
            .map { ids ->
                ids.mapNotNull { id ->
                    try {
                        getRecordInfo(id.toLong())
                    } catch (e: Exception) {
                        Log.e("WithdrawService", "getRecordInfo type=$type id=$id error=$e")
                        null
                    }
                }
            }
            .doFinally {
                loading.set(false)
            }
            .subscribe({ records ->
                Log.d("WithdrawService", "type=$type, ${records.map { it.lockedId }}")
                // 空页且未拉满总数：视为 RPC 抖动，不置 allLoaded，允许后续 resync
                allLoaded.set(
                    when {
                        records.isNotEmpty() && records.size < itemsPerPage -> true
                        records.isEmpty() && itemsCount >= maxNum -> true
                        records.isEmpty() && itemsCount < maxNum -> {
                            Log.w("WithdrawService", "type=$type empty page at start=$itemsCount maxNum=$maxNum, keep retryable")
                            false
                        }
                        else -> false
                    }
                )
                val infos = records.map {
                    WithdrawModule.WithDrawLockedInfo(it.lockedId.toLong(),
                        it.unlockHeight.toLong(),
                        it.recordInfo?.releaseHeight?.toLong(),
                        NodeCovertFactory.formatSafe(it.amount),
                        it.amount,
                        it.address, it.recordInfo?.votedAddr?.value, it.recordInfo?.frozenAddr?.value,
                        (it.recordInfo?.releaseHeight == BigInteger.ZERO && it.unlockHeight.toLong() < (evmKitManager.evmKit.lastBlockHeight ?: 0))
                                || (it.unlockHeight == BigInteger.ZERO && (it.recordInfo?.releaseHeight?.toLong() ?: 0) < (evmKitManager.evmKit.lastBlockHeight ?: 0)),
                        if (it.recordInfo?.votedAddr?.value == zeroAddress || type > 0) null else it.unlockHeight > BigInteger.ZERO
                    )
                }
                // 先更新页码再 loadNext，避免仍用旧 loadedPageNumberLocked 导致重复/漏页
                loadedPageNumberLocked = page
                if (infos.isNotEmpty()) {
                    Log.d("WithdrawService", "type=$type save=${infos.size}")
                    repository?.save(
                        infos.map {
                            LockRecordInfo(
                                it.id,
                                it.unlockHeight,
                                it.releaseHeight,
                                it.value,
                                it.address,
                                it.address2,
                                it.frozenAddr,
                                getContract(type),
                                evmKitManager.evmKit.receiveAddress.hex,
                                type,
                                it.withdrawEnable
                            )
                        }
                    )
                    loadNext()
                }
                // 空页且未完成：不推进页码（否则会永久跳过该段 ID），留给 resync 重试
                lockedIdsItemsLocked.addAll(infos)
                itemsSubjectAvailable.onNext(lockedIdsItemsLocked)
                LockRecordManager.emit()
            }, {
                Log.e("WithdrawService", "loadLocked type=$type error=$it")
                allLoaded.set(false)
                LockRecordManager.emit()
            }).let {
                disposables.add(it)
            }
    }

    fun loadNext() {
        loading.set(false)
        if (!allLoaded.get()) {
            loadLocked(loadedPageNumberLocked + 1)
        }
    }

    fun getContract(type: Int): String {
        return when(type) {
            1 -> safe4.AccountManagerContractAddr4ac6
            2 -> safe4.AccountManagerContractAddr91b2
            else -> safe4.safe4SwapContractAddress
        }.lowercase()
    }

    fun getRecordInfo(id: Long): LockedRecord {
        val info = safe4.getRecordByID(id, type)
        val recordUseInfo = if (type == 0) safe4.getRecordUseInfo(id.toInt()) else null
        return LockedRecord(info.id, info.amount, info.addr.value, info.unlockHeight, recordUseInfo)
    }

    fun start() {
        loadLocked(0)
    }

    /** 强制从链上重新拉取本 type 的锁仓 ID（小额/中额打开页面时用）。 */
    fun resync() {
        cancel = false
        allLoaded.set(false)
        loading.set(false)
        loadedPageNumberLocked = 0
        maxNum = -1
        lockedIdsItemsLocked.clear()
        loadLocked(0)
    }

    fun updateLockedInfo() {
        val idList = repository?.getRecordIds(getContract(type), evmKitManager.evmKit.receiveAddress.hex)
        idList?.let {ids ->
            ids.forEach {
                if (cancel) return
                try {
                    val record = getRecordInfo(it)
                    if (record.lockedId == BigInteger.ZERO) {
                        repository?.delete(it, getContract(type))
                    } else {
                        val recordInfo = LockRecordInfo(
                            record.lockedId.toLong(),
                            record.unlockHeight.toLong(),
                            record.recordInfo?.releaseHeight?.toLong(),
                            record.amount,
                            record.address,
                            record.recordInfo?.votedAddr?.value,
                            record.recordInfo?.frozenAddr?.value,
                            getContract(type),
                            evmKitManager.evmKit.receiveAddress.hex,
                            type
                        )
                        // 更新锁仓信息
                        repository?.update(recordInfo)
                    }
                } catch (e: Exception) {
                    android.util.Log.e("deleteLockedInfo", "error=$e")
                }
            }
        }
    }

    fun getRecordTotal(): Long {
        return safe4.getAccountTotalAmount(safe4.address.hex, 0).num.toLong()
             + safe4.getAccountTotalAmount(safe4.address.hex, 1).num.toLong()
             + safe4.getAccountTotalAmount(safe4.address.hex, 2).num.toLong()
    }


    override fun clear() {
        disposables.clear()
    }

    fun cancel() {
        this.cancel = true
    }

    companion object {
        const val itemsPerPage = 20
    }
}

data class LockedRecord(
    val lockedId: BigInteger,
    val amount: BigInteger,
    val address: String,
    val unlockHeight: BigInteger,
    val recordInfo: RecordUseInfo?
)