package io.horizontalsystems.walletkit.modules.send.evm.settings

import io.horizontalsystems.walletkit.core.Warning
import io.horizontalsystems.walletkit.core.isCoroutineCancellation
import io.horizontalsystems.walletkit.entities.DataState
import io.horizontalsystems.walletkit.modules.evmfee.GasData
import io.horizontalsystems.walletkit.modules.evmfee.IEvmFeeService
import io.horizontalsystems.ethereumkit.models.TransactionData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import io.horizontalsystems.walletkit.modules.evmfee.Transaction as TransactionFeeData

class SendEvmSettingsService(
    private val feeService: IEvmFeeService,
    private val nonceService: SendEvmNonceService
) {
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    private var feeState: DataState<TransactionFeeData>? = null

    var state: DataState<Transaction> = DataState.Loading
        private set(value) {
            field = value
            _stateFlow.tryEmit(value)
        }
    private val _stateFlow: MutableSharedFlow<DataState<Transaction>> =
        MutableSharedFlow(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val stateFlow: Flow<DataState<Transaction>> = _stateFlow.asSharedFlow()

    suspend fun start() {
        if (started) return
        started = true
        coroutineScope.launch {
            feeService.transactionStatusFlow.collect {
                feeState = it
                sync()
            }
        }
        coroutineScope.launch {
            nonceService.stateFlow.collect {
                sync()
            }
        }
        coroutineScope.launch {
            nonceService.start()
        }
    }

    fun clear() {
        started = false
        coroutineScope.cancel()
        feeService.clear()
    }

    private fun sync() {
        val feeState = feeState
        val nonceState = nonceService.state

        state = when {
            feeState == DataState.Loading -> DataState.Loading
            nonceState == DataState.Loading -> DataState.Loading
            feeState is DataState.Error -> {
                if (feeState.error.isCoroutineCancellation()) return
                feeState
            }
            nonceState is DataState.Error -> {
                if (nonceState.error.isCoroutineCancellation()) return
                nonceState
            }
            feeState is DataState.Success && nonceState is DataState.Success -> {
                val feeData = feeState.data
                val nonceData = nonceState.data

                val errors = feeData.errors.ifEmpty { nonceData.errors }
                val warnings = if (errors.isEmpty())
                    feeData.warnings.ifEmpty { nonceData.warnings }
                else
                    listOf()

                DataState.Success(
                    Transaction(
                        transactionData = feeData.transactionData,
                        gasData = feeData.gasData,
                        nonce = nonceData.nonce,
                        default = feeData.default && nonceData.default,
                        warnings = warnings,
                        errors = errors
                    )
                )
            }
            else -> DataState.Loading
        }
    }

    suspend fun reset() {
        feeService.reset()
        nonceService.reset()
    }

    data class Transaction(
        val transactionData: TransactionData,
        val gasData: GasData,
        val nonce: Long?,
        val default: Boolean,
        val warnings: List<Warning> = listOf(),
        val errors: List<Throwable> = listOf()
    )

}
