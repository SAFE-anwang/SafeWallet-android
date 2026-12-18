package io.horizontalsystems.bankwallet.modules.sendevmtransaction

import android.util.Log
import com.anwang.utils.ContractUtil
import com.example.pancakeswap.contract.v3.NonfungiblePositionManagerV3
import io.horizontalsystems.walletkit.core.*
import io.horizontalsystems.walletkit.core.managers.EvmKitWrapper
import io.horizontalsystems.walletkit.core.managers.EvmLabelManager
import io.horizontalsystems.walletkit.entities.DataState
import io.horizontalsystems.bankwallet.modules.send.evm.SendEvmData
import io.horizontalsystems.walletkit.modules.send.evm.settings.SendEvmSettingsService
import io.horizontalsystems.bankwallet.modules.send.evm.settings.nonce
import io.horizontalsystems.walletkit.core.managers.sendSingle
import io.horizontalsystems.walletkit.modules.swap.liquidity.util.Connect
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.Constants
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.TransactionContractSend
import io.horizontalsystems.ethereumkit.core.hexStringToByteArray
import io.horizontalsystems.ethereumkit.decorations.TransactionDecoration
import io.horizontalsystems.ethereumkit.models.Address
import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.ethereumkit.models.GasPrice
import io.horizontalsystems.ethereumkit.models.TransactionData
import io.horizontalsystems.wsafekit.Web3jUtils
import io.reactivex.BackpressureStrategy
import io.reactivex.Flowable
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.subjects.PublishSubject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.web3j.crypto.Credentials
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.request.Transaction
import org.web3j.tx.gas.StaticGasProvider
import org.web3j.utils.Numeric
import java.math.BigInteger
import kotlin.collections.toString

interface ISendEvmTransactionService {
    val state: SendEvmTransactionService.State
    val stateObservable: Flowable<SendEvmTransactionService.State>

    val txDataState: SendEvmTransactionService.TxDataState

    val sendState: SendEvmTransactionService.SendState
    val sendStateObservable: Flowable<SendEvmTransactionService.SendState>

    val ownAddress: Address

    val settingsService: SendEvmSettingsService

    suspend fun start()
    fun send(logger: AppLogger)
    fun addLiqudity(logger: AppLogger)
    fun methodName(input: ByteArray): String?
    fun clear()
}

class SendEvmTransactionService(
    private val sendEvmData: SendEvmData,
    private val evmKitWrapper: EvmKitWrapper,
    override val settingsService: SendEvmSettingsService,
    private val evmLabelManager: EvmLabelManager
) : Clearable, ISendEvmTransactionService {
    private val disposable = CompositeDisposable()
    // Independent of the caller's withContext: fee/nonce updates must not cancel each other
    // or the settings listener when one child fails.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    private val evmKit = evmKitWrapper.evmKit
    private val stateSubject = PublishSubject.create<State>()

    override var state: State = State.NotReady()
        private set(value) {
            field = value
            stateSubject.onNext(value)
        }
    override val stateObservable: Flowable<State> = stateSubject.toFlowable(BackpressureStrategy.BUFFER)

    private val sendStateSubject = PublishSubject.create<SendState>()
    override var sendState: SendState = SendState.Idle
        private set(value) {
            field = value
            sendStateSubject.onNext(value)
        }
    override val sendStateObservable: Flowable<SendState> = sendStateSubject.toFlowable(BackpressureStrategy.BUFFER)

    override var txDataState: TxDataState = TxDataState(
        sendEvmData.transactionData,
        sendEvmData.additionalInfo,
        evmKit.decorate(sendEvmData.transactionData)
    )
        private set

    override val ownAddress: Address = evmKit.receiveAddress

    override suspend fun start() {
        if (started) return
        started = true
        scope.launch {
            settingsService.stateFlow.collect { sync(it) }
        }
        scope.launch {
            settingsService.start()
        }
    }

    private fun sync(settingsState: DataState<SendEvmSettingsService.Transaction>) {
        when (settingsState) {
            is DataState.Error -> {
                if (settingsState.error.isCoroutineCancellation()) return
                state = State.NotReady(errors = listOf(settingsState.error))
                syncTxDataState()
            }
            DataState.Loading -> {
                state = State.NotReady()
            }
            is DataState.Success -> {
                syncTxDataState(settingsState.data)

                val warnings = settingsState.data.warnings + sendEvmData.warnings
                state = if (settingsState.data.errors.isNotEmpty()) {
                    State.NotReady(warnings, settingsState.data.errors)
                } else {
                    State.Ready(warnings)
                }
            }
        }
    }

    override fun send(logger: AppLogger) {
        if (state !is State.Ready) {
            logger.info("state is not Ready: ${state.javaClass.simpleName}")
            return
        }
        val txConfig = settingsService.state.dataOrNull ?: return
        sendState = SendState.Sending
        logger.info("sending tx ${txConfig.nonce}")
        if (txConfig.transactionData.isSafeUsdt) {
            sendSafeToUsdtTransaction(logger)
            return
        }
        if (txConfig.transactionData.safe4Swap != 0) {
            evmKitWrapper.sendSafe4Swap(txConfig.transactionData)
                .subscribeIO({
                    sendState = SendState.Sent(it.hexStringToByteArray())
                    logger.info("success $it")
                }, { error ->
                    if (!error.isCoroutineCancellation()) {
                        sendState = SendState.Failed(error)
                        logger.warning("failed", error)
                    }
                })
                .let { disposable.add(it) }
            return
        }
        // SRC20 linear/batch lock must run before native SAFE4 line-lock (times != -1).
        if (sendEvmData.transactionData.isSRC20Lock) {
            evmKitWrapper.src20Lock(txConfig.transactionData)
                .subscribeIO({
                    sendState = SendState.Sent(it.hexStringToByteArray())
                    logger.info("src20 lock success $it")
                }, { error ->
                    if (!error.isCoroutineCancellation()) {
                        sendState = SendState.Failed(error)
                        logger.warning("src20 lock failed", error)
                    }
                })
                .let { disposable.add(it) }
            return
        }
        if (txConfig.transactionData.times != -1) {
            evmKitWrapper.sendSafe4LineLock(txConfig.transactionData)
                .subscribeIO({
                    sendState = SendState.Sent(it.hexStringToByteArray())
                    logger.info("line lock success $it")
                }, { error ->
                    if (!error.isCoroutineCancellation()) {
                        sendState = SendState.Failed(error)
                        logger.warning("failed", error)
                    }
                })
                .let { disposable.add(it) }
            return
        }
        evmKitWrapper.sendSingle(
            txConfig.transactionData,
            txConfig.gasData.gasPrice,
            txConfig.gasData.gasLimit,
            txConfig.nonce,
            false,
            sendEvmData.transactionData.lockTime
        )
            .subscribeIO({ fullTransaction ->
                sendState = SendState.Sent(fullTransaction.transaction.hash)
                logger.info("success")
            }, { error ->
                if (!error.isCoroutineCancellation()) {
                    sendState = SendState.Failed(error)
                    logger.warning("failed", error)
                }
            })
            .let { disposable.add(it) }
    }

    private fun sendSafeToUsdtTransaction(logger: AppLogger) {
        val nonce = settingsService.nonce ?: return
        sendState = SendState.Sending
        val txConfig = settingsService.state.dataOrNull ?: return

        logger.info("sending tx")
        GlobalScope.launch {
            try {
                val web3j: Web3j = Connect.connect(evmKitWrapper.evmKit.chain)
                val contract = txConfig.transactionData.to.hex
                val gasPrice: BigInteger = web3j.ethGasPrice()
                    .send()
                    .gasPrice
                val credentials = Credentials.create(evmKitWrapper.signer!!.privateKey.toString(16))
                val ethEstimateGas = web3j.ethEstimateGas(
                    Transaction.createFunctionCallTransaction(
                        evmKitWrapper.evmKit.receiveAddress.hex,
                        null,
                        gasPrice,
                        BigInteger.ZERO,
                        contract,
                        BigInteger.ZERO,
                        sendEvmData.transactionData.input.toString(Charsets.UTF_8),
                    )
                ).send()
                Log.d("sendSafeToUsdtTransaction", "${sendEvmData.transactionData.input.toString(Charsets.UTF_8)}")
                Log.d("sendSafeToUsdtTransaction", "${credentials.address}")
                Log.d("sendSafeToUsdtTransaction", "${evmKitWrapper.evmKit.receiveAddress.hex}")
                if (ethEstimateGas.error != null) {
                    Log.e("sendSafeToUsdtTransaction", "error=${ethEstimateGas.error.data}, ${ethEstimateGas.error.message}")
//                    throw java.lang.Exception(ethEstimateGas.error.message)
                }
                evmKitWrapper.evmKit.estimateGas(sendEvmData.transactionData)
                val gasLimit = ethEstimateGas.amountUsed.multiply(BigInteger.valueOf(6))
                    .divide(BigInteger.valueOf(5))

//                Log.d("safeToUsdt", "gasLimit=$gasLimit")
                val hash = TransactionContractSend.send(
                    web3j, credentials,
                    contract,
                    sendEvmData.transactionData.input.toString(Charsets.UTF_8),
                    BigInteger.ZERO,
                    nonce.toBigInteger(),
                    gasPrice,
                    gasLimit
                )
                withContext(Dispatchers.Main) {
                    sendState = SendState.Sent(hash.toByteArray())
                    logger.info("success")
                }
            } catch (e: Exception) {
                if (!e.isCoroutineCancellation()) {
                    withContext(Dispatchers.Main) {
                        sendState = SendState.Failed(e)
                        logger.warning("failed", e)
                    }
                }
            }
        }
    }

    override fun addLiqudity(logger: AppLogger) {
        /*if (state !is State.Ready) {
            logger.info("state is not Ready: ${state.javaClass.simpleName}")
            return
        }*/
//        val txConfig = settingsService.state.dataOrNull ?: return
        // Confirmation UI enables via getFee() and does not host EvmFeeCellViewModel,
        // so feeService never starts and settingsService.nonce stays null. Resolve
        // nonce from the chain instead of silently returning with no UI feedback.
        sendState = SendState.Sending

        logger.info("sending tx")
        GlobalScope.launch {
            try {
                val web3j: Web3j = Connect.connect(evmKitWrapper.evmKit.chain)
                val nonce = settingsService.nonce?.toBigInteger()
                    ?: web3j.ethGetTransactionCount(
                        evmKitWrapper.evmKit.receiveAddress.hex,
                        DefaultBlockParameterName.PENDING
                    ).send().transactionCount
                if (sendEvmData.transactionData.isV3) {
                    val positionManagerAddress = when (evmKitWrapper.evmKit.chain) {
                        Chain.Ethereum -> Constants.DEX.UNISWAP_V3_POSITION_MANAGER_ADDRESS
                        Chain.BinanceSmartChain -> Constants.DEX.PANCAKE_V3_POSITION_MANAGER_ADDRESS
                        Chain.SafeFourTestNet,
                        Chain.SafeFour -> Constants.DEX.SAFESWAP_V3_POSITION_MANAGER_ADDRESS
                        else -> Constants.DEX.PANCAKE_V3_POSITION_MANAGER_ADDRESS
                    }
                    val gasPrice = web3j.ethGasPrice().send().gasPrice
                    val value = if ((evmKit.chain == Chain.SafeFour || evmKit.chain == Chain.SafeFourTestNet) && !sendEvmData.transactionData.isBothErc) {
                        sendEvmData.transactionData.value
                    } else {
                        BigInteger.ZERO
                    }
                    // Confirmation 页面可能停留较久，刷新 mint calldata 末尾 deadline，避免 Transaction too old。
                    val mintData = refreshMintDeadline(sendEvmData.transactionData.input).toHexString()
                    Log.d("addLiquidity", "gasPrice=$gasPrice, value=$value")
                    Log.e("addLiquidity", "data=$mintData")

                    val from = evmKitWrapper.evmKit.receiveAddress.hex
                    val callTx = Transaction.createFunctionCallTransaction(
                        from, null, null, null, positionManagerAddress, value, mintData
                    )
                    val callResult = web3j.ethCall(callTx, DefaultBlockParameterName.LATEST).send()
                    if (callResult.hasError()) {
                        val reason = decodeRevertReason(callResult.error.data)
                            ?: callResult.error.message
                            ?: "execution reverted"
                        Log.e("addLiquidity", "ethCall error=${callResult.error.data}, $reason")
                        sendState = SendState.Failed(Exception(reason))
                        return@launch
                    }
                    if (callResult.value == null || callResult.value == "0x" || callResult.value == "0x0") {
                        // Some nodes return empty value on revert without populating error.
                        Log.e("addLiquidity", "ethCall empty result, treat as revert")
                        sendState = SendState.Failed(Exception("execution reverted"))
                        return@launch
                    }

                    val estimateTx = Transaction.createFunctionCallTransaction(
                        from, null, null, null, positionManagerAddress, value, mintData
                    )
                    val checkResult = web3j.ethEstimateGas(estimateTx).send()
                    // V3 mint estimate 常略偏低；给 50% 缓冲即可。过大的 gasLimit 会让
                    // maxFee*gasLimit 预留超过用户 ETH 余额，触发 Insufficient funds。
                    val minGasLimit = BigInteger.valueOf(550_000)
                    val gasLimit = if (checkResult.hasError() || checkResult.amountUsed == null) {
                        Log.e(
                            "addLiquidity",
                            "ethEstimateGas error=${checkResult.error?.data}, ${checkResult.error?.message}; fallback gas"
                        )
                        minGasLimit
                    } else {
                        val buffered = checkResult.amountUsed
                            .multiply(BigInteger.valueOf(3))
                            .divide(BigInteger.valueOf(2))
                        if (buffered > minGasLimit) buffered else minGasLimit
                    }
                    Log.d("addLiquidity", "gasLimit=$gasLimit estimate=${checkResult.amountUsed}")

                    val gasProvider = StaticGasProvider(gasPrice, gasLimit)
                    val positionManager = NonfungiblePositionManagerV3(
                        positionManagerAddress = positionManagerAddress,
                        web3j = web3j,
                        credentials = credentialsFromSigner(),
                        gasProvider = gasProvider,
                        chainId = evmKitWrapper.evmKit.chain.id.toLong(),
                        value = value,
                        eip1559 = evmKitWrapper.evmKit.chain.isEIP1559Supported,
                    )
                    val result = positionManager.mint(mintData)
                    Log.e("addLiquidity", "result=$result")
                    withContext(Dispatchers.Main) {
                        if (result.success && result.transactionHash != null) {
                            sendState = SendState.Sent(result.transactionHash.toByteArray())
                            logger.info("success")
                        } else {
                            sendState = SendState.Failed(Exception(result.errorMessage ?: "Failed"))
                        }
                    }
                } else {
                    val routerAddress = when (evmKitWrapper.evmKit.chain) {
                        Chain.Ethereum -> Constants.DEX.UNISWAP_V2_ROUTER_ADDRESS
                        Chain.BinanceSmartChain -> Constants.DEX.PANCAKE_V2_ROUTER_ADDRESS
                        Chain.SafeFourTestNet,
                        Chain.SafeFour -> Constants.DEX.SAFESWAP_SAFE4_V2_ROUTER_ADDRESS
                        else -> Constants.DEX.PANCAKE_V2_ROUTER_ADDRESS
                    }
                    val gasPrice: BigInteger = web3j.ethGasPrice()
                            .send()
                            .getGasPrice()
                    val value = if ((evmKit.chain == Chain.SafeFour || evmKit.chain == Chain.SafeFourTestNet) && !sendEvmData.transactionData.isBothErc) {
                        sendEvmData.transactionData.value
                    } else {
                        BigInteger.ZERO
                    }
                    val estimateGas = web3j.ethEstimateGas(
                        org.web3j.protocol.core.methods.request.Transaction.createFunctionCallTransaction(
                            evmKitWrapper.evmKit.receiveAddress.hex,
                            null,
                            gasPrice,
                            java.math.BigInteger.ZERO,
                            routerAddress,
                            value,
                            sendEvmData.transactionData.input.toHexString()
                        )
                    ).send()
                    if (estimateGas.hasError()) {
                        Log.e("addLiquidity", "value=$value, error=${estimateGas.error.data}, ${estimateGas.error.message}")
                        sendState = SendState.Failed(Exception(estimateGas.error.message))
                        return@launch
                    }
                    val gasLimit =
                        estimateGas.amountUsed.multiply(java.math.BigInteger.valueOf(6)).divide(java.math.BigInteger.valueOf(5))
                    Log.d("addLiquidity", "gasLimit=$gasLimit")
                    val hash = TransactionContractSend.send(
                        web3j, credentialsFromSigner(),
                            routerAddress,
                        sendEvmData.transactionData.input.toHexString(),
                        value,
                        nonce,
                            gasPrice,
                        gasLimit,
                        evmKitWrapper.evmKit.chain.id.toLong()
                    )

                    withContext(Dispatchers.Main) {
                        if (hash != null) {
                            sendState = SendState.Sent(hash.toByteArray())
                            logger.info("success")
                        } else {
                            sendState = SendState.Failed(Exception("Failed"))
                        }
                    }

                }
            } catch (e: Exception) {
                if (!e.isCoroutineCancellation()) {
                    withContext(Dispatchers.Main) {
                        sendState = SendState.Failed(e)
                        logger.warning("failed", e)
                    }
                }
            }
        }
    }

    override fun methodName(input: ByteArray): String? =
        evmLabelManager.methodLabel(input)

    override fun clear() {
        started = false
        disposable.clear()
        scope.cancel()
        settingsService.clear()
    }

    private fun syncTxDataState(transaction: SendEvmSettingsService.Transaction? = null) {
        val transactionData = transaction?.transactionData ?: sendEvmData.transactionData
        txDataState = TxDataState(transactionData, sendEvmData.additionalInfo, evmKit.decorate(transactionData))
    }

    private fun credentialsFromSigner(): Credentials {
        val keyHex = evmKitWrapper.signer!!.privateKey.toString(16).padStart(64, '0')
        return Credentials.create(keyHex)
    }

    /**
     * Uniswap/Pancake V3 mint((...)) calldata ends with uint256 deadline.
     * Rebuild deadline at send time so confirmation-screen idle time does not expire it.
     */
    private fun refreshMintDeadline(input: ByteArray, ttlSeconds: Long = 20 * 60): ByteArray {
        // selector(4) + 11 * 32-byte mint fields
        if (input.size < 4 + 32 * 11) return input
        val refreshed = input.copyOf()
        val deadline = BigInteger.valueOf(System.currentTimeMillis() / 1000 + ttlSeconds)
        val deadlineBytes = Numeric.toBytesPadded(deadline, 32)
        System.arraycopy(deadlineBytes, 0, refreshed, refreshed.size - 32, 32)
        return refreshed
    }

    private fun decodeRevertReason(data: String?): String? {
        if (data.isNullOrBlank() || data == "0x" || data.length < 10) return null
        return try {
            val hex = Numeric.cleanHexPrefix(data)
            // Error(string) selector = 08c379a0
            if (!hex.startsWith("08c379a0") || hex.length < 8 + 64 + 64) return null
            val length = BigInteger(hex.substring(8 + 64, 8 + 128), 16).toInt()
            val strStart = 8 + 128
            val strEnd = strStart + length * 2
            if (strEnd > hex.length) return null
            String(Numeric.hexStringToByteArray(hex.substring(strStart, strEnd)), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    sealed class State {
        class Ready(val warnings: List<Warning> = listOf()) : State()
        class NotReady(val warnings: List<Warning> = listOf(), val errors: List<Throwable> = listOf()) : State()
    }

    data class TxDataState(
        val transactionData: TransactionData?,
        val additionalInfo: SendEvmData.AdditionalInfo?,
        val decoration: TransactionDecoration?
    )

    sealed class SendState {
        object Idle : SendState()
        object Sending : SendState()
        class Sent(val transactionHash: ByteArray) : SendState()
        class Failed(val error: Throwable) : SendState()
    }

    sealed class TransactionError : Throwable() {
        class InsufficientBalance(val requiredBalance: BigInteger) : TransactionError()
    }

}
