package io.horizontalsystems.bankwallet.modules.safe4.node.vote

import android.os.Parcelable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import cash.z.ecc.android.sdk.ext.collectWith
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.HSCaution
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.adapters.BaseEvmAdapter
import io.horizontalsystems.walletkit.core.managers.ConnectivityManager
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.amount.SendAmountService
import io.horizontalsystems.bankwallet.modules.safe4.node.CreateViewItem
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordInfoRepository
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordManager
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory.Node_Lock_Day
import io.horizontalsystems.walletkit.modules.safe4.node.NodeInfo
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeViewItem
import io.horizontalsystems.bankwallet.modules.safe4.node.SafeFourNodeService
import io.horizontalsystems.bankwallet.modules.safe4.node.withdraw.WithdrawModule
import io.horizontalsystems.walletkit.modules.xrate.XRateService
import io.horizontalsystems.marketkit.models.Token
import io.reactivex.disposables.CompositeDisposable
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.RawValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.BigInteger
import java.util.concurrent.atomic.AtomicBoolean
import io.horizontalsystems.walletkit.modules.safe4.node.LockRecordInfo

class SafeFourVoteViewModel(
    val wallet: @RawValue Wallet,
    val sendToken: Token,
    val nodeId: Int,
    val isSuper: Boolean,
    val isJoin: Boolean,
    val adapter: ISendEthereumAdapter,
    private val nodeService: SafeFourNodeService,
    private val lockVoteService: SafeFourLockedVoteService,
    private val xRateService: XRateService,
    private val amountService: SendAmountService,
    val coinMaxAllowedDecimals: Int,
    private val repository: LockRecordInfoRepository,
    private val connectivityManager: ConnectivityManager
) : ViewModelUiState<VoteUiState>() {
    val fiatMaxAllowedDecimals = App.appConfigProvider.fiatDecimal
    var coinRate by mutableStateOf(xRateService.getRate(sendToken.coin.uid))
        private set

    var lockRecordTotal = 0
    var offset = 0
    var page = 0
    val limit = 20
    private val loading = AtomicBoolean(false)

    val tabs = if (isSuper && !isJoin) SafeFourVoteModule.Tab.values() else arrayOf(SafeFourVoteModule.Tab.SafeVote)
    val tabs2 = if (isSuper && !isJoin) SafeFourVoteModule.Tab2.values() else arrayOf(SafeFourVoteModule.Tab2.Creator)

    private var nodeInfo: NodeInfo? = null

    private var amountState = amountService.stateFlow.value

    private var lockIdsInfo: MutableList<LockIdsInfo>? = null
    private var lockIdsInfoLocked: List<LockIdsInfo>? = null
    private var proposalLockIdsInfoLocked: List<LockIdsInfo>? = null
    private var joinAmount =
        if (isSuper)
            NodeCovertFactory.Super_Node_Partner_Join_Amount
        else
            NodeCovertFactory.Master_Node_Partner_Join_Amount

    private var isLockVote = false

    private val disposables = CompositeDisposable()

    init {
        amountService.stateFlow.collectWith(viewModelScope) {
            handleUpdatedAmountState(it)
        }

        /*lockVoteService.itemsObservable
                .subscribeIO {
                    lockIdsInfo = it.map {
                        LockIdsInfo(it.lockId, it.lockValue, it.enable, getChecked(it.lockId), it.unlockHeight, it.releaseHeight, it.address)
                    }
                    emitState()
                }
                .let {
                    disposables.add(it)
                }*/

        /*lockVoteService.itemsObservableLocked
                .subscribeIO {
                    lockIdsInfoLocked = it.map {
                        LockIdsInfo(it.lockId, it.lockValue, it.enable, false, it.unlockHeight, it.releaseHeight, it.address)
                    }
                    emitState()
                }
                .let {
                    disposables.add(it)
                }*/

        /*lockVoteService.mineItemsObservable
                .subscribeIO {
                    proposalLockIdsInfoLocked = it.map {
                        LockIdsInfo(it.lockId, it.lockValue, it.enable, getCheckedProposal(it.lockId), it.unlockHeight, it.releaseHeight, it.address)
                    }
                    emitState()
                }
                .let {
                    disposables.add(it)
                }*/

        nodeService.nodeInfoObservable.subscribeIO {
            nodeInfo = it
            emitState()
        }.let {
            disposables.add(it)
        }

        viewModelScope.launch {
            LockRecordManager.recordState.collectLatest {
                withContext(Dispatchers.IO) {
                    getTotal()
                }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
//            lockVoteService.loadItems(0)
//            lockVoteService.loadItemsLocked(0)
            nodeService.getNodeInfo(nodeId)
//            lockVoteService.getMinProposalNum()
            getTotal()
        }
        if(isJoin) {
            onEnterAmount(BigDecimal(joinAmount))
        }
    }

    private fun getTotal() {
        lockRecordTotal = repository.getVoteTotal(adapter.evmKitWrapper.evmKit.receiveAddress.hex)
        android.util.Log.d("LockedInfoViewModel", "total nun=$lockRecordTotal")
        if (page == 0) {
            getData()
        }
    }


    private fun getData() {
        if (loading.get())  return
        loading.set(true)
        if (lockRecordTotal == 0 || lockRecordTotal == (lockIdsInfo?.size ?: 0))   return
        try {
            offset = page * limit
            val lastBlockHeight = adapter.evmKitWrapper.evmKit.lastBlockHeight?: 0L
            val records = repository.getVoteRecordsPaged(adapter.evmKitWrapper.evmKit.receiveAddress.hex, limit, offset)
            android.util.Log.d("LockedInfoViewModel", "get cache data: page=$page, offset=$offset, result=${records.map { it.id }}")
            if (records.isNotEmpty()) {
                val lockInfo = records.map {
                    LockIdsInfo(
                        it.id,
                        it.value,
                        lockVoteService.lockEnableVote(it),
                        getChecked(it.id),
                        it.unlockHeight?.toBigInteger() ?: BigInteger.ZERO,
                        it.releaseHeight?.toBigInteger() ?: BigInteger.ZERO,
                        it.address
                    )
                }
                initIfNeed()
                lockIdsInfo?.addAll(lockInfo)
                android.util.Log.e("LockedInfoViewModel", "lockIdsInfo=${lockIdsInfo?.map { "${it.lockId}=${it.enable}" }}")
            }
            if (records.isNotEmpty() && records.size == limit && lockRecordTotal > (lockIdsInfo?.size ?: 0)) {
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
        if (lockIdsInfo == null) {
            lockIdsInfo = mutableListOf()
        }
    }

    fun start() {
        viewModelScope.launch(Dispatchers.Default) {
            getTotal()
            getData()
        }
    }

    override fun createState() = if (nodeInfo == null) {
        VoteUiState(
                nodeInfo = null,
                availableBalance = amountState.availableBalance,
                amountCaution = amountState.amountCaution,
                canBeSend = amountState.canBeSend && (amountState.amount?.toInt() ?: 0) >= 1,
                recordVoteCanSend = getRecordVoteCanSend(),
                lockIdInfo = NodeCovertFactory.convertLockIdItemView(getLockInfos()),
                creatorList = NodeCovertFactory.convertCreatorList(nodeInfo, adapter.evmKitWrapper.evmKit.receiveAddress.hex),
                joinSlider = getJoinAmountSlider()
        )
    } else {
        VoteUiState(
                nodeInfo = NodeCovertFactory.createNoteItemView(0, nodeInfo!!, isSuper),
                availableBalance = amountState.availableBalance,
                amountCaution = amountState.amountCaution,
                creator = nodeInfo!!.incentivePlan.creator.toFloat() / 100,
                creatorText = "${nodeInfo!!.incentivePlan.creator}%",
                partner = nodeInfo!!.incentivePlan.partner.toFloat() / 100,
                partnerText = "${nodeInfo!!.incentivePlan.partner}%",
                voter = nodeInfo!!.incentivePlan.voter.toFloat() / 100,
                voterText = "${nodeInfo!!.incentivePlan.voter}%",
                canBeSend = amountState.canBeSend && (amountState.amount?.toInt() ?: 0) >= 1,
                recordVoteCanSend = getRecordVoteCanSend(),
                lockIdInfo = NodeCovertFactory.convertLockIdItemView(getLockInfos()),
                creatorList = NodeCovertFactory.convertCreatorList(nodeInfo, adapter.evmKitWrapper.evmKit.receiveAddress.hex),
                remainingShares = App.numberFormatter.formatCoinFull(NodeCovertFactory.valueConvert(nodeInfo!!.availableLimit), "SAFE", 2),
                joinSlider = getJoinAmountSlider()
        )
    }

    private fun getLockInfos(): List<LockIdsInfo>? {
        if (lockIdsInfo == null) {
            return null
        }
        val list = mutableListOf<LockIdsInfo>()
        list.addAll(lockIdsInfo!!)

        android.util.Log.d("LockedInfoViewModel", "vote lock record size=${list.size}")
        return list.sortedByDescending { it.enable }
    }

    private fun getRecordVoteCanSend(): Boolean {
        return lockIdsInfo?.filter { it.checked }?.isNotEmpty() == true
    }

    fun onEnterAmount(amount: BigDecimal?) {
        amountService.setAmount(amount)
    }

    private fun handleUpdatedAmountState(amountState: SendAmountService.State) {
        this.amountState = amountState

        emitState()
    }

    fun hasConnection(): Boolean {
        return connectivityManager.isConnected
    }

    fun setIsLockVote(isLockVote: Boolean) {
        this.isLockVote
    }

    fun getSafeVoteData(): VoteData? {
        return this.amountState.amount?.let {
            return VoteData(
                    it.movePointRight((adapter as BaseEvmAdapter).decimal).toBigInteger(),
                    isJoin,
                    true,
                    nodeInfo!!.addr,
                    nodeInfo!!.id,
                    nodeInfo!!.name,
                    nodeInfo!!.description,
                    emptyList()
            )
        }
    }

    fun getLockVoteData(): VoteData? {
        val selectLock = (lockIdsInfo?.filter { it.checked } ?: listOf()) + (proposalLockIdsInfoLocked?.filter { it.checked } ?: listOf())
        if (selectLock.isNullOrEmpty())   return null
        return VoteData(
                BigInteger.ZERO,
                isJoin,
                false,
                nodeInfo!!.addr,
                nodeInfo!!.id,
                nodeInfo!!.name,
                nodeInfo!!.description,
                selectLock
        )
    }

    fun getAppendRegisterData(): VoteData? {
            return VoteData(
                    NodeCovertFactory.scaleConvert(joinAmount),
                    true,
                    false,
                    nodeInfo!!.addr,
                    nodeInfo!!.id,
                    nodeInfo!!.name,
                    nodeInfo!!.description,
                    emptyList()
            )
    }

    private fun getChecked(lockId: Long): Boolean {
        val info = lockIdsInfo?.find { it.lockId == lockId }
        return info?.checked ?: false
    }

    private fun getCheckedProposal(lockId: Long): Boolean {
        val info = proposalLockIdsInfoLocked?.find { it.lockId == lockId }
        return info?.checked ?: false
    }

    fun checkLockVote(lockId: Long, checked: Boolean) {
        lockIdsInfo?.forEach { lockIdInfo ->
            if (lockId == lockIdInfo.lockId) {
                lockIdInfo.checked = !lockIdInfo.checked
            }
        }
        lockIdsInfoLocked?.forEach { lockIdInfo ->
            if (lockId == lockIdInfo.lockId) {
                lockIdInfo.checked = !lockIdInfo.checked
            }
        }
        proposalLockIdsInfoLocked?.forEach { lockIdInfo ->
            if (lockId == lockIdInfo.lockId) {
                lockIdInfo.checked = !lockIdInfo.checked
            }
        }
        emitState()
    }

    fun selectAllLock(checked: Boolean) {
        lockIdsInfo?.forEach { lockIdsInfo ->
            if (lockIdsInfo.enable) {
                lockIdsInfo.checked = checked
            }
        }
        lockIdsInfoLocked?.forEach { lockIdsInfo ->
            if (lockIdsInfo.enable) {
                lockIdsInfo.checked = checked
            }
        }
        proposalLockIdsInfoLocked?.forEach { lockIdsInfo ->
            if (lockIdsInfo.enable) {
                lockIdsInfo.checked = checked
            }
        }
        emitState()
    }

    fun onBottomReached() {
        viewModelScope.launch(Dispatchers.IO) {
//            lockVoteService.loadNext()
            getData()
        }
    }

    fun selectJoinAmount(amount: Int) {
        joinAmount = amount

        onEnterAmount(BigDecimal(amount))
    }

    private fun getJoinAmountList(): List<JoinAmount> {
        if (nodeInfo == null) return emptyList()

        val amount = NodeCovertFactory.valueConvert(nodeInfo!!.founders.sumOf { it.amount }).toInt()
        val availableAmount = if (isSuper) {
            NodeCovertFactory.Super_Node_Create_Amount - amount
        } else {
            NodeCovertFactory.Master_Node_Create_Amount - amount
        }
        val count = if (isSuper) {
            availableAmount / NodeCovertFactory.Super_Node_Partner_Join_Amount
        } else {
            availableAmount / NodeCovertFactory.Master_Node_Partner_Join_Amount
        }
        val list = mutableListOf<JoinAmount>()
        for (i in 0 until count) {
            val amount = if (isSuper) {
                (i + 1 ) * NodeCovertFactory.Super_Node_Partner_Join_Amount
            } else {
                (i + 1 ) *  NodeCovertFactory.Master_Node_Partner_Join_Amount
            }
            val bean = JoinAmount(
                    amount,
                    joinAmount == amount
            )
            list.add(bean)
        }
        return list
    }

    private fun getJoinAmountSlider(): JoinAmountSlider {
        val step = if (isSuper) {
            NodeCovertFactory.Super_Node_Partner_Join_Amount
        } else {
            NodeCovertFactory.Master_Node_Partner_Join_Amount
        }
        if (nodeInfo == null) return JoinAmountSlider(step, step, 0)

        val amount = NodeCovertFactory.valueConvert(nodeInfo!!.founders.sumOf { it.amount }).toInt()
        val availableAmount = if (isSuper) {
            NodeCovertFactory.Super_Node_Create_Amount - amount
        } else {
            NodeCovertFactory.Master_Node_Create_Amount - amount
        }
        /*val list = mutableListOf<JoinAmount>()
        for (i in 0 until count) {
            val amount = if (isSuper) {
                (i + 1 ) * NodeCovertFactory.Super_Node_Partner_Join_Amount
            } else {
                (i + 1 ) *  NodeCovertFactory.Master_Node_Partner_Join_Amount
            }
            val bean = JoinAmount(
                    amount,
                    joinAmount == amount
            )
            list.add(bean)
        }*/
        return JoinAmountSlider(step, step, availableAmount)
    }
}

@Parcelize
data class VoteData(
        val vaule: BigInteger,
        val isAppendRegister: Boolean,
        val isSafeVote: Boolean,
        val dstAddr: String,
        val nodeId: Int,
        val nodeName: String,
        val nodeDesc: String,
        val recordsIds: List<LockIdsInfo> = listOf(),
        val lockDay: Int = Node_Lock_Day
): Parcelable {

}

@Parcelize
data class LockIdsInfo(
        val lockId: Long,
        val lockValue: BigInteger,
        val enable: Boolean,
        var checked: Boolean = false,
        val unlockHeight: BigInteger,
        val releaseHeight: BigInteger,
        val address: String?,
        val address2: String? = null,
): Parcelable {

}

data class LockIdsView(
        val index: Int,
        val lockIds: String,
        val lockValue: String,
        val enable: Boolean,
        val checked: Boolean = false
)

data class JoinAmount(
        val value: Int,
        var selected: Boolean
)

data class JoinAmountSlider(
        val step: Int = 0,
        val min: Int = 0,
        val max: Int = 0
)

data class VoteUiState (
        val nodeInfo: NodeViewItem?,
        val availableBalance: BigDecimal,
        val amountCaution: HSCaution?,
        val canBeSend: Boolean,
        val recordVoteCanSend: Boolean,
        val creator: Float = 0f,
        val creatorText: String = "0%",
        val partner: Float = 0f,
        val partnerText: String = "0%",
        val voter: Float = 0f,
        val voterText: String = "0%",
        val remainingShares: String = "",
        val lockIdInfo: List<LockIdsView>? = null,
        val creatorList: List<CreateViewItem> = listOf(),
        val joinSlider: JoinAmountSlider
)
