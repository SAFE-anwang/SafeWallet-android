package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import android.util.Log
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.bankwallet.modules.safe4.src20.SRC20LockedInfoService
import io.horizontalsystems.bankwallet.modules.safe4.src20.SRCLockManager
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.entities.Wallet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.web3j.abi.datatypes.Address

class SRC20LinearLockRecordsViewModel(
    private val safe4Wallet: Wallet,
    private val rpc: RpcBlockchainSafe4,
) : ViewModelUiState<SRC20LinearLockRecordsViewModel.UiState>() {

    private var items: List<SRC20LinearLockModule.RecordItem> = emptyList()
    private var loading = false

    init {
        refresh()
    }

    fun refresh() {
        if (loading) return
        loading = true
        emitState()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                syncFromChain()
                items = loadItems()
            } catch (e: Exception) {
                Log.e("SRC20LinearLockRecords", "refresh failed", e)
            } finally {
                loading = false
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
                            App.appDatabase.src20RecordDao().insert(
                                io.horizontalsystems.walletkit.entities.SRC20LockedInfo(
                                    id = record.id.toLong().toString(),
                                    address = record.addr.value.lowercase(),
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
        val symbolMap = App.walletManager.activeWallets
            .filter { it.token.type is TokenType.Eip20 }
            .associate {
                (it.token.type as TokenType.Eip20).address.lowercase() to it.token.coin.code
            }
        return App.appDatabase.src20RecordDao()
            .getAllByAddress(rpc.address.hex.lowercase(), chainType)
            .map {
                val decimals = 18
                SRC20LinearLockModule.RecordItem(
                    id = it.id,
                    contract = it.contract,
                    symbol = symbolMap[it.contract.lowercase()] ?: "SRC20",
                    amount = it.amount,
                    amountText = NodeCovertFactory.formatSafe(it.amount, decimals, symbolMap[it.contract.lowercase()] ?: "SRC20"),
                    lockDay = it.lockDay,
                    unlockHeight = it.unlockHeight,
                    withdrawEnable = it.unlockHeight > 0 && height >= it.unlockHeight && it.id != "0",
                )
            }
    }

    override fun createState() = UiState(items = items, loading = loading)

    data class UiState(
        val items: List<SRC20LinearLockModule.RecordItem>,
        val loading: Boolean,
    )
}
