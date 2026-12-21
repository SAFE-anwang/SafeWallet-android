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
import io.horizontalsystems.walletkit.entities.SRC20LockedInfo
import io.horizontalsystems.walletkit.entities.Wallet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    private var loadError: Boolean = false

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
        loadError = false
        emitState()
        viewModelScope.launch(Dispatchers.IO) {
            var chainFailed = false
            try {
                val symbolMap = tokenMetaByContract()
                // Show the last local unlockable rows first; height/chain refresh follows.
                val cachedHeight = rpc.lastBlockHeight ?: 0L
                val cached = loadUnlockableFromLocal(symbolMap, cachedHeight)
                if (cached.isNotEmpty()) {
                    items = preserveChecks(cached)
                    emitState()
                }

                val height = resolveBlockHeight()
                // Same source of truth as 线性锁仓记录: local rows with unlockHeight reached.
                val fromLocal = loadUnlockableFromLocal(symbolMap, height)
                val fromChain = try {
                    loadAvailableFromChain(collectContracts(), symbolMap)
                } catch (e: Exception) {
                    chainFailed = true
                    Log.e("SRC20LinearLockWithdraw", "chain load failed", e)
                    emptyList()
                }
                items = preserveChecks(
                    (fromLocal + fromChain)
                        .distinctBy { "${it.contract.lowercase()}|${it.id}" }
                        .sortedWith(
                            compareBy(
                                { it.contract.lowercase() },
                                { it.id.toBigIntegerOrNull() ?: BigInteger.ZERO }
                            )
                        )
                )
                loadError = items.isEmpty() && chainFailed && fromLocal.isEmpty()
            } catch (e: Exception) {
                Log.e("SRC20LinearLockWithdraw", "refresh failed", e)
                try {
                    val height = rpc.lastBlockHeight ?: 0L
                    items = preserveChecks(loadUnlockableFromLocal(tokenMetaByContract(), height))
                    loadError = items.isEmpty()
                } catch (fallback: Exception) {
                    Log.e("SRC20LinearLockWithdraw", "local fallback failed", fallback)
                    items = emptyList()
                    loadError = true
                }
            } finally {
                loading = false
                emitState()
            }
        }
    }

    private suspend fun resolveBlockHeight(): Long {
        var height = rpc.lastBlockHeight ?: 0L
        if (height > 0L) return height
        // Kit may not have synced height yet; brief retries avoid marking everything locked.
        repeat(3) {
            delay(400)
            height = rpc.lastBlockHeight ?: 0L
            if (height > 0L) return height
        }
        return 0L
    }

    private fun collectContracts(): List<String> {
        val set = linkedSetOf<String>()
        App.walletManager.activeWallets
            .filter {
                it.account == safe4Wallet.account &&
                    it.token.blockchainType is BlockchainType.SafeFour &&
                    it.token.type is TokenType.Eip20
            }
            .forEach { set += (it.token.type as TokenType.Eip20).address.lowercase() }
        App.appDatabase.customTokenDao().getAll()
            .forEach { set += it.address.lowercase() }
        val chainType = if (App.localStorage.isSafe4TestNet) 1 else 0
        App.appDatabase.src20RecordDao()
            .getAllByAddress(rpc.address.hex.lowercase(), chainType)
            .forEach { set += it.contract.lowercase() }
        return set.toList()
    }

    private fun tokenMetaByContract(): Map<String, Pair<String, Int>> {
        val map = linkedMapOf<String, Pair<String, Int>>()
        App.appDatabase.customTokenDao().getAll().forEach { token ->
            val address = token.address.lowercase()
            val symbol = token.symbol.takeIf { it.isNotBlank() } ?: return@forEach
            map[address] = symbol to (token.decimals.toIntOrNull() ?: 18)
        }
        App.walletManager.activeWallets
            .filter {
                it.account == safe4Wallet.account &&
                    it.token.blockchainType is BlockchainType.SafeFour &&
                    it.token.type is TokenType.Eip20
            }
            .forEach { wallet ->
                val address = (wallet.token.type as TokenType.Eip20).address.lowercase()
                val code = wallet.token.coin.code.takeIf { it.isNotBlank() } ?: return@forEach
                map[address] = code to wallet.token.decimals
            }
        return map
    }

    private fun loadAvailableFromChain(
        contracts: List<String>,
        symbolMap: Map<String, Pair<String, Int>>,
    ): List<SRC20LinearLockModule.RecordItem> {
        val owner = rpc.address.hex
        val chainType = if (App.localStorage.isSafe4TestNet) 1 else 0
        val result = mutableListOf<SRC20LinearLockModule.RecordItem>()
        val cacheRows = mutableListOf<SRC20LockedInfo>()

        contracts.forEach { contract ->
            val availableNum = rpcCall(retries = 2) {
                rpc.src20LockFactory.getAvailableIDNum(Address(contract), Address(owner)).toInt()
            } ?: 0
            if (availableNum <= 0) return@forEach

            var offset = 0
            val page = 20
            var consecutiveEmpty = 0
            while (offset < availableNum) {
                val ids = rpcCall(retries = 2) {
                    rpc.src20LockFactory.getAvailableIDs(
                        Address(contract),
                        Address(owner),
                        offset.toBigInteger(),
                        page.toBigInteger()
                    )
                }
                if (ids == null) {
                    // Stop this contract on hard RPC failure; keep what we already have.
                    Log.w("SRC20LinearLockWithdraw", "getAvailableIDs failed contract=$contract offset=$offset")
                    break
                }
                if (ids.isEmpty()) {
                    consecutiveEmpty++
                    if (consecutiveEmpty >= 2) break
                    offset += page
                    continue
                }
                consecutiveEmpty = 0
                ids.forEach { id ->
                    val record = rpcCall(retries = 2) {
                        rpc.src20LockFactory.getRecordByID(Address(contract), id)
                    } ?: return@forEach
                    val idStr = record.id.toString()
                    val meta = symbolMap[contract]
                    val symbol = meta?.first ?: "SRC20"
                    val decimals = meta?.second ?: 18
                    val unlockHeight = record.unlockHeight.toLong()
                    result.add(
                        SRC20LinearLockModule.RecordItem(
                            id = idStr,
                            contract = contract,
                            symbol = symbol,
                            amount = record.amount,
                            amountText = NodeCovertFactory.formatSafe(record.amount, decimals, symbol),
                            lockDay = record.lockDay.toInt(),
                            unlockHeight = unlockHeight,
                            // getAvailableIDs already returns unlockable records only.
                            withdrawEnable = true,
                            checked = false,
                        )
                    )
                    cacheRows.add(
                        SRC20LockedInfo(
                            id = idStr,
                            address = owner.lowercase(),
                            amount = record.amount,
                            lockDay = record.lockDay.toInt(),
                            startHeight = record.startHeight.toLong(),
                            unlockHeight = unlockHeight,
                            contract = contract,
                            chainType = chainType,
                        )
                    )
                }
                offset += ids.size
            }
        }

        if (cacheRows.isNotEmpty()) {
            runCatching { App.appDatabase.src20RecordDao().insert(cacheRows) }
        }
        return result
            .distinctBy { "${it.contract.lowercase()}|${it.id}" }
            .sortedWith(compareBy({ it.contract }, { it.id.toBigIntegerOrNull() ?: BigInteger.ZERO }))
    }

    /**
     * Mirrors [SRC20LinearLockRecordsViewModel] unlockable rows so the withdraw page
     * shows the same entries labeled 「可解锁」 on the records screen.
     */
    private fun loadUnlockableFromLocal(
        symbolMap: Map<String, Pair<String, Int>>,
        height: Long,
    ): List<SRC20LinearLockModule.RecordItem> {
        val chainType = if (App.localStorage.isSafe4TestNet) 1 else 0
        val owner = normalizeAddress(rpc.address.hex)
        val ownerBare = owner.removePrefix("0x")
        val dao = App.appDatabase.src20RecordDao()
        val rows = (
            dao.getAllByAddress(owner, chainType) +
                dao.getAllByAddress(ownerBare, chainType) +
                dao.getAllByAddress(rpc.address.hex, chainType) +
                dao.getAllByAddress(rpc.address.hex.lowercase(), chainType)
            )
            .distinctBy { "${it.contract.lowercase()}|${it.id}" }
            .filter { row ->
                normalizeAddress(row.address).removePrefix("0x") == ownerBare
            }
        Log.d(
            "SRC20LinearLockWithdraw",
            "local unlockable candidates=${rows.size} height=$height owner=$owner"
        )
        return rows
            .filter { row ->
                // Same rule as records page: unlockHeight reached and not withdrawn (id != 0).
                row.id != "0" &&
                    row.unlockHeight > 0L &&
                    (height <= 0L || height >= row.unlockHeight)
            }
            .map { row ->
                val contract = row.contract.lowercase()
                val (symbol, decimals) = symbolMap[contract] ?: ("SRC20" to 18)
                SRC20LinearLockModule.RecordItem(
                    id = row.id,
                    contract = contract,
                    symbol = symbol,
                    amount = row.amount,
                    amountText = NodeCovertFactory.formatSafe(row.amount, decimals, symbol),
                    lockDay = row.lockDay,
                    unlockHeight = row.unlockHeight,
                    withdrawEnable = true,
                    checked = false,
                )
            }
            .distinctBy { "${it.contract}|${it.id}" }
    }

    private fun normalizeAddress(hex: String): String {
        val lower = hex.trim().lowercase()
        return if (lower.startsWith("0x")) lower else "0x$lower"
    }

    private fun preserveChecks(
        next: List<SRC20LinearLockModule.RecordItem>,
    ): List<SRC20LinearLockModule.RecordItem> {
        val checked = items
            .filter { it.checked }
            .map { "${it.contract.lowercase()}|${it.id}" }
            .toSet()
        if (checked.isEmpty()) return next
        return next.map { item ->
            if ("${item.contract.lowercase()}|${item.id}" in checked) item.copy(checked = true) else item
        }
    }

    private fun <T> rpcCall(retries: Int, block: () -> T): T? {
        var last: Exception? = null
        repeat(retries + 1) { attempt ->
            try {
                return block()
            } catch (e: Exception) {
                last = e
                Log.w("SRC20LinearLockWithdraw", "rpc attempt=$attempt failed: ${e.message}")
                if (attempt < retries) {
                    try {
                        Thread.sleep(300L * (attempt + 1))
                    } catch (_: InterruptedException) {
                        return null
                    }
                }
            }
        }
        if (last != null) {
            Log.e("SRC20LinearLockWithdraw", "rpc exhausted", last)
        }
        return null
    }

    fun toggle(contract: String, id: String) {
        val key = "${contract.lowercase()}|$id"
        items = items.map {
            if ("${it.contract.lowercase()}|${it.id}" == key) it.copy(checked = !it.checked) else it
        }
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
                list.groupBy { it.contract.lowercase() }.forEach { (contract, rows) ->
                    val ids = rows.map { BigInteger(it.id) }
                    ids.chunked(50).forEach { chunk ->
                        evmKitWrapper.src20WithdrawByIds(contract, chunk).await()
                    }
                }
                val withdrawn = list.map { "${it.contract.lowercase()}|${it.id}" }.toSet()
                items = items.filter { "${it.contract.lowercase()}|${it.id}" !in withdrawn }
                val chainType = if (App.localStorage.isSafe4TestNet) 1 else 0
                list.groupBy { it.contract.lowercase() }.forEach { (contract, rows) ->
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
        loadError = loadError,
        enableWithdraw = items.any { it.checked && it.withdrawEnable },
        enableWithdrawAll = items.any { it.withdrawEnable },
    )

    data class UiState(
        val items: List<SRC20LinearLockModule.RecordItem>,
        val loading: Boolean,
        val loadError: Boolean,
        val enableWithdraw: Boolean,
        val enableWithdrawAll: Boolean,
    )
}
