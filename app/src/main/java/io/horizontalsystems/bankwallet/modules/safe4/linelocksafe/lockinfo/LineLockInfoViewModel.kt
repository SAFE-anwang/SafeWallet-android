package io.horizontalsystems.bankwallet.modules.safe4.linelocksafe.lockinfo

import androidx.lifecycle.viewModelScope
import io.horizontalsystems.bankwallet.entities.transactionrecords.evm.evmInput
import io.horizontalsystems.bankwallet.entities.transactionrecords.evm.evmValue
import io.horizontalsystems.bankwallet.modules.balance.token.itemsObservable
import io.horizontalsystems.bankwallet.modules.safe4.linelocksafe.LineLockSafeModule
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.shorten
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.walletkit.core.toHexString
import io.horizontalsystems.walletkit.entities.TransactionValue
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.entities.transactionrecords.evm.ContractCallTransactionRecord
import io.horizontalsystems.walletkit.helpers.DateHelper
import io.horizontalsystems.walletkit.modules.balance.token.TokenTransactionsService
import io.horizontalsystems.walletkit.modules.transactions.TransactionItem
import io.horizontalsystems.walletkit.modules.transactions.TransactionViewItemFactory
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.math.BigInteger
import java.util.Date

class LineLockInfoViewModel(
    val wallet: Wallet,
    private val transactionsService: TokenTransactionsService,
    private val transactionViewItem2Factory: TransactionViewItemFactory,
    private val showUnlockedOnly: Boolean = false,
) : ViewModelUiState<LineLockSafeModule.LineLockInfoUiState>() {

    private var lockInfos: List<LineLockSafeModule.LineLockInfo>? = null
    private var lockedAmount = BigInteger.ZERO
    private val disposables = CompositeDisposable()

    private val walletAddress: String =
        (App.adapterManager.getAdapterForWallet(wallet) as? ISendEthereumAdapter)
            ?.evmKitWrapper?.evmKit?.receiveAddress?.hex
            ?.lowercase()
            .orEmpty()

    init {
        transactionsService.itemsObservable
            .subscribeIO {
                val filter = it.filter { item -> item.record is ContractCallTransactionRecord }
                updateTransactions(filter)
                if (it.size == 20) {
                    transactionsService.loadNext()
                }
            }
            .let {
                disposables.add(it)
            }
        viewModelScope.launch(Dispatchers.IO) {
            transactionsService.start()
        }
    }

    override fun createState(): LineLockSafeModule.LineLockInfoUiState {
        return LineLockSafeModule.LineLockInfoUiState(
            NodeCovertFactory.formatSafe(lockedAmount),
            lockInfos
        )
    }

    private fun updateTransactions(items: List<TransactionItem>) {
        if (showUnlockedOnly) {
            updateUnlockRecords(items)
        } else {
            updateLockRecords(items)
        }
    }

    /** 锁仓记录：解析 batchDeposit4One 线性锁仓交易 */
    private fun updateLockRecords(items: List<TransactionItem>) {
        lockedAmount = BigInteger.ZERO
        val temp = mutableListOf<LineLockSafeModule.LineLockInfo>()
        items.forEach { item ->
            val record = item.record as? ContractCallTransactionRecord ?: return@forEach
            record.evmInput?.let { input ->
                val inputString = input.toHexString()
                if (inputString.length < 10) return@let
                val method = inputString.substring(0, 10)
                if (method == METHOD_BATCH_DEPOSIT_4_ONE) {
                    val address = inputString.substring(34, 74)
                    val times = inputString.substring(75, 138).toInt(16)
                    val spaceDay = inputString.substring(139, 202).toInt(16)
                    val startDay = inputString.substring(203, inputString.length).toInt(16)
                    val txValue = record.evmValue
                    if (times <= 0) return@let
                    val value = txValue.divide(times.toBigInteger())
                    val formatValue = NodeCovertFactory.formatSafe(value)
                    lockedAmount += txValue
                    for (i in 1..times) {
                        temp.add(
                            LineLockSafeModule.LineLockInfo(
                                value = formatValue,
                                days = (startDay + i * spaceDay) / 30,
                                address = "0x$address",
                            )
                        )
                    }
                }
            }
        }
        lockInfos = temp
        emitState()
    }

    /**
     * 解锁记录：合约 0x…1010、方法 withdrawByID、归属当前钱包的交易。
     * TokenTransactionsService 仅包含本钱包交易；ContractCall 中 contractAddress 为被调用合约。
     */
    private fun updateUnlockRecords(items: List<TransactionItem>) {
        lockedAmount = BigInteger.ZERO
        val temp = mutableListOf<LineLockSafeModule.LineLockInfo>()
        if (walletAddress.isBlank()) {
            lockInfos = emptyList()
            emitState()
            return
        }
        items.forEach { item ->
            val record = item.record as? ContractCallTransactionRecord ?: return@forEach
            if (!record.contractAddress.equals(ACCOUNT_MANAGER_CONTRACT, ignoreCase = true)) {
                return@forEach
            }
            val input = record.evmInput ?: return@forEach
            val inputHex = input.toHexString()
            if (inputHex.length < 10) return@forEach
            if (!inputHex.substring(0, 10).equals(METHOD_WITHDRAW_BY_ID, ignoreCase = true)) {
                return@forEach
            }
            // 仅展示本钱包发起的 withdrawByID（to 合约 1010，from/归属为当前钱包）
            val amountWei = incomingAmountWei(record)
            if (amountWei <= BigInteger.ZERO) return@forEach
            lockedAmount += amountWei
            val txHash = record.transactionHash.let { hash ->
                if (hash.startsWith("0x", ignoreCase = true)) hash else "0x$hash"
            }
            temp.add(
                LineLockSafeModule.LineLockInfo(
                    value = NodeCovertFactory.formatSafe(amountWei),
                    days = 0,
                    address = txHash.shorten(8),
                    unlockDateText = DateHelper.formatDate(
                        Date(record.timestamp * 1000),
                        "yyyy-MM-dd HH:mm"
                    ),
                    transactionId = txHash,
                    explorerUrl = App.transactionAdapterManager
                        .getAdapter(record.source)
                        ?.getTransactionUrl(record.transactionHash),
                )
            )
        }
        lockInfos = temp
        emitState()
    }

    private fun incomingAmountWei(record: ContractCallTransactionRecord): BigInteger {
        var sum = BigInteger.ZERO
        for (event in record.incomingEvents) {
            val coinValue = event.value as? TransactionValue.CoinValue ?: continue
            val decimal = coinValue.decimalValue.abs()
            sum += decimal.movePointRight(coinValue.decimals).stripTrailingZeros().toBigInteger()
        }
        if (sum > BigInteger.ZERO) return sum
        // Fallback: some withdraws surface amount via mainValue / native value helpers.
        val main = record.mainValue as? TransactionValue.CoinValue
        if (main != null) {
            return main.decimalValue.abs().movePointRight(main.decimals).stripTrailingZeros().toBigInteger()
        }
        return record.evmValue
    }

    override fun onCleared() {
        disposables.clear()
        super.onCleared()
    }

    companion object {
        private const val ACCOUNT_MANAGER_CONTRACT = "0x0000000000000000000000000000000000001010"
        /** batchDeposit4One — SAFE 线性锁仓 */
        private const val METHOD_BATCH_DEPOSIT_4_ONE = "0x9c4ee6bf"
        /** withdrawByID(uint256[]) */
        private const val METHOD_WITHDRAW_BY_ID = "0xc28423ec"
    }
}
