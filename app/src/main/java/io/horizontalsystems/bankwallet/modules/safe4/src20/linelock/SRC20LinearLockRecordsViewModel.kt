package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import android.util.Log
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.bankwallet.modules.safe4.src20.SRC20LockedInfoService
import io.horizontalsystems.bankwallet.modules.safe4.src20.SRCLockManager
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

class SRC20LinearLockRecordsViewModel(
    private val safe4Wallet: Wallet,
    private val evmKitWrapper: EvmKitWrapper,
    private val rpc: RpcBlockchainSafe4,
) : ViewModelUiState<SRC20LinearLockRecordsViewModel.UiState>() {

    private var items: List<SRC20LinearLockModule.RecordItem> = emptyList()
    private var loading = false
    private var withdrawing = false

    private val _sendResult = MutableStateFlow<SendResult?>(null)
    val sendResultFlow: StateFlow<SendResult?> = _sendResult.asStateFlow()
    var sendResult: SendResult?
        get() = _sendResult.value
        set(value) { _sendResult.value = value }

    init {
        refresh()
    }

    fun refresh() {
        if (loading || withdrawing) return
        loading = true
        emitState()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Paint the last synced rows immediately; chain scan updates them after.
                val cached = loadItems()
                if (cached.isNotEmpty()) {
                    items = cached
                    emitState()
                }
                syncFromChain()
                items = loadItems()
            } catch (e: Exception) {
                Log.e("SRC20LinearLockRecords", "refresh failed", e)
                runCatching {
                    val cached = loadItems()
                    if (cached.isNotEmpty()) items = cached
                }
            } finally {
                loading = false
                emitState()
            }
        }
    }

    fun withdraw(item: SRC20LinearLockModule.RecordItem) {
        if (!item.withdrawEnable || withdrawing) return
        withdrawing = true
        sendResult = SendResult.Sending
        emitState()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                evmKitWrapper.src20WithdrawByIds(
                    item.contract,
                    listOf(BigInteger(item.id)),
                ).await()
                val chainType = if (App.localStorage.isSafe4TestNet) 1 else 0
                item.id.toLongOrNull()?.let { id ->
                    App.appDatabase.src20RecordDao().delete(
                        listOf(id),
                        item.contract.lowercase(),
                        chainType,
                    )
                }
                items = items.filterNot {
                    it.contract.equals(item.contract, ignoreCase = true) && it.id == item.id
                }
                sendResult = SendResult.Sent()
            } catch (e: Exception) {
                Log.e("SRC20LinearLockRecords", "withdraw failed", e)
                sendResult = SendResult.Failed(NodeCovertFactory.createCaution(e))
            } finally {
                withdrawing = false
                emitState()
            }
        }
    }

    private fun syncFromChain() {
        val address = rpc.address.hex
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

        contracts.forEach { contract ->
            val service = SRC20LockedInfoService(rpc, contract)
            service.updateLockInfo()
            // Load locked + total pages from chain into local cache.
            val total = try {
                rpc.src20LockFactory.getTotalIDNum(Address(contract), Address(address)).toInt()
            } catch (_: Exception) {
                0
            }
            var offset = 0
            val page = 20
            while (offset < total) {
                try {
                    val ids = rpc.src20LockFactory.getTotalIDs(
                        Address(contract),
                        Address(address),
                        offset.toBigInteger(),
                        page.toBigInteger()
                    )
                    val chainType = if (App.localStorage.isSafe4TestNet) 1 else 0
                    ids.forEach { id ->
                        val record = try {
                            rpc.src20LockFactory.getRecordByID(Address(contract), id)
                        } catch (_: Exception) {
                            null
                        }
                        if (record != null) {
                            Log.d("SRC20LockRecords", "record=$record")
                            val addr = record.addr.value.trim().lowercase().let {
                                if (it.startsWith("0x")) it else "0x$it"
                            }
                            App.appDatabase.src20RecordDao().insert(
                                io.horizontalsystems.walletkit.entities.SRC20LockedInfo(
                                    id = record.id.toString(),
                                    address = addr,
                                    amount = record.amount,
                                    lockDay = record.lockDay.toInt(),
                                    startHeight = record.startHeight.toLong(),
                                    unlockHeight = record.unlockHeight.toLong(),
                                    contract = contract,
                                    chainType = chainType,
                                )
                            )
                        }
                    }
                    if (ids.isEmpty()) break
                    offset += ids.size
                } catch (e: Exception) {
                    Log.e("SRC20LinearLockRecords", "page load failed $contract", e)
                    break
                }
            }
        }
        SRCLockManager.syncLockInfo()
    }

    private fun loadItems(): List<SRC20LinearLockModule.RecordItem> {
        val chainType = if (App.localStorage.isSafe4TestNet) 1 else 0
        val height = rpc.lastBlockHeight ?: 0L
        val tokenMeta = tokenMetaByContract()
        val owner = rpc.address.hex.trim().lowercase().let {
            if (it.startsWith("0x")) it else "0x$it"
        }
        val ownerBare = owner.removePrefix("0x")
        val dao = App.appDatabase.src20RecordDao()
        val rows = (
            dao.getAllByAddress(owner, chainType) +
                dao.getAllByAddress(ownerBare, chainType) +
                dao.getAllByAddress(rpc.address.hex.lowercase(), chainType)
            ).distinctBy { "${it.contract.lowercase()}|${it.id}" }
        return rows.map {
                val contract = it.contract.lowercase()
                val (symbol, decimals) = tokenMeta[contract] ?: ("SRC20" to 18)
                SRC20LinearLockModule.RecordItem(
                    id = it.id,
                    contract = it.contract,
                    symbol = symbol,
                    amount = it.amount,
                    amountText = NodeCovertFactory.formatSafe(it.amount, decimals, symbol),
                    lockDay = it.lockDay,
                    unlockHeight = it.unlockHeight,
                    withdrawEnable = it.unlockHeight > 0 && height >= it.unlockHeight && it.id != "0",
                )
            }
    }

    /** Prefer enabled Safe4 wallet code/decimals; fall back to CustomToken registry. */
    private fun tokenMetaByContract(): Map<String, Pair<String, Int>> {
        val map = linkedMapOf<String, Pair<String, Int>>()
        App.appDatabase.customTokenDao().getAll().forEach { token ->
            val address = token.address.lowercase()
            val decimals = token.decimals.toIntOrNull() ?: 18
            val symbol = token.symbol.takeIf { it.isNotBlank() } ?: return@forEach
            map[address] = symbol to decimals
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

    override fun createState() = UiState(
        items = items,
        loading = loading,
        withdrawing = withdrawing,
    )

    data class UiState(
        val items: List<SRC20LinearLockModule.RecordItem>,
        val loading: Boolean,
        val withdrawing: Boolean,
    )
}
