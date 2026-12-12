package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import android.util.Log
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.bankwallet.modules.send.SendResult
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.managers.EvmKitWrapper
import io.horizontalsystems.walletkit.entities.Wallet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.rx2.await
import org.web3j.abi.datatypes.Address
import java.math.BigInteger

class SRC20LinearLockWithdrawViewModel(
    private val safe4Wallet: Wallet,
    private val evmKitWrapper: EvmKitWrapper,
    private val rpc: RpcBlockchainSafe4,
) : ViewModelUiState<SRC20LinearLockWithdrawViewModel.UiState>() {

    private var items: List<SRC20LinearLockModule.RecordItem> = emptyList()
    private var loading = false

    private val _sendResult = MutableStateFlow<SendResult?>(null)
    val sendResultFlow: StateFlow<SendResult?> = _sendResult.asStateFlow()
    var sendResult: SendResult?
        get() = _sendResult.value
        set(value) { _sendResult.value = value }

    init {
        refresh()
    }

    fun refresh() {
        if (loading) return
        loading = true
        emitState()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                items = loadAvailableFromChain()
            } catch (e: Exception) {
                Log.e("SRC20LinearLockWithdraw", "refresh failed", e)
                items = emptyList()
            } finally {
                loading = false
                emitState()
            }
        }
    }

    private fun loadAvailableFromChain(): List<SRC20LinearLockModule.RecordItem> {
        val address = rpc.address.hex
        val height = rpc.lastBlockHeight ?: 0L
        val symbolMap = App.walletManager.activeWallets
            .filter { it.token.type is TokenType.Eip20 }
            .associate {
                (it.token.type as TokenType.Eip20).address.lowercase() to
                    (it.token.coin.code to it.token.decimals)
            }
        val contracts = App.walletManager.activeWallets
            .filter {
                it.account == safe4Wallet.account &&
                    it.token.blockchainType is BlockchainType.SafeFour &&
                    it.token.type is TokenType.Eip20
            }
            .map { (it.token.type as TokenType.Eip20).address.lowercase() }
            .distinct()
            .ifEmpty {
                App.appDatabase.customTokenDao().getAll().map { it.address.lowercase() }.distinct()
            }

        val result = mutableListOf<SRC20LinearLockModule.RecordItem>()
        contracts.forEach { contract ->
            val availableNum = try {
                rpc.src20LockFactory.getAvailableIDNum(Address(contract), Address(address)).toInt()
            } catch (_: Exception) {
                0
            }
            if (availableNum <= 0) return@forEach
            var offset = 0
            val page = 50
            while (offset < availableNum) {
                val ids = try {
                    rpc.src20LockFactory.getAvailableIDs(
                        Address(contract),
                        Address(address),
                        offset.toBigInteger(),
                        page.toBigInteger()
                    )
                } catch (_: Exception) {
                    emptyList()
                }
                if (ids.isEmpty()) break
                ids.forEach { id ->
                    val record = try {
                        rpc.src20LockFactory.getRecordByID(Address(contract), id)
                    } catch (_: Exception) {
                        null
                    } ?: return@forEach
                    val meta = symbolMap[contract]
                    val symbol = meta?.first ?: "SRC20"
                    val decimals = meta?.second ?: 18
                    result.add(
                        SRC20LinearLockModule.RecordItem(
                            id = record.id.toLong().toString(),
                            contract = contract,
                            symbol = symbol,
                            amount = record.amount,
                            amountText = NodeCovertFactory.formatSafe(record.amount, decimals, symbol),
                            lockDay = record.lockDay.toInt(),
                            unlockHeight = record.unlockHeight.toLong(),
                            withdrawEnable = height >= record.unlockHeight.toLong(),
                            checked = false,
                        )
                    )
                }
                offset += ids.size
            }
        }
        return result.sortedBy { it.id.toLongOrNull() ?: 0L }
    }

    fun toggle(id: String) {
        items = items.map {
            if (it.id == id) it.copy(checked = !it.checked) else it
        }
        emitState()
    }

    fun toggleAll(checked: Boolean) {
        items = items.map { it.copy(checked = checked && it.withdrawEnable) }
        emitState()
    }

    fun withdrawSelected() {
        val selected = items.filter { it.checked && it.withdrawEnable }
        if (selected.isEmpty()) return
        withdraw(selected)
    }

    fun withdrawAll() {
        val available = items.filter { it.withdrawEnable }
        if (available.isEmpty()) return
        withdraw(available)
    }

    private fun withdraw(list: List<SRC20LinearLockModule.RecordItem>) {
        sendResult = SendResult.Sending
        viewModelScope.launch(Dispatchers.IO) {
            try {
                list.groupBy { it.contract }.forEach { (contract, rows) ->
                    val ids = rows.map { BigInteger(it.id) }
                    // Chunk to avoid oversized txs
                    ids.chunked(50).forEach { chunk ->
                        evmKitWrapper.src20WithdrawByIds(contract, chunk).await()
                    }
                }
                val withdrawn = list.map { it.id }.toSet()
                items = items.filter { it.id !in withdrawn }
                // Drop local cache rows so records screen stays consistent.
                val chainType = if (App.localStorage.isSafe4TestNet) 1 else 0
                list.groupBy { it.contract }.forEach { (contract, rows) ->
                    App.appDatabase.src20RecordDao().delete(
                        rows.mapNotNull { it.id.toLongOrNull() },
                        contract,
                        chainType
                    )
                }
                sendResult = SendResult.Sent()
                emitState()
            } catch (e: Exception) {
                Log.e("SRC20LinearLockWithdraw", "withdraw failed", e)
                sendResult = SendResult.Failed(NodeCovertFactory.createCaution(e))
            }
        }
    }

    override fun createState() = UiState(
        items = items,
        loading = loading,
        enableWithdraw = items.any { it.checked && it.withdrawEnable },
        enableWithdrawAll = items.any { it.withdrawEnable },
    )

    data class UiState(
        val items: List<SRC20LinearLockModule.RecordItem>,
        val loading: Boolean,
        val enableWithdraw: Boolean,
        val enableWithdrawAll: Boolean,
    )
}
