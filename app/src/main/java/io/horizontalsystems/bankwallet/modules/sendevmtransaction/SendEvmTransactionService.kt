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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.web3j.crypto.Credentials
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.request.Transaction
import org.web3j.tx.gas.StaticGasProvider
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
        withContext(Dispatchers.IO) {
            launch {
                settingsService.stateFlow
                    .collect {
                        sync(it)
                    }
            }
            launch {
                settingsService.start()
            }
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
        val nonce = settingsService.nonce ?: return
        sendState = SendState.Sending

        logger.info("sending tx")
        GlobalScope.launch {
            try {
                val web3j: Web3j = Connect.connect(evmKitWrapper.evmKit.chain)
                if (sendEvmData.transactionData.isV3) {
                    val positionManagerAddress = when (evmKitWrapper.evmKit.chain) {
                        Chain.Ethereum -> Constants.DEX.UNISWAP_V3_POSITION_MANAGER_ADDRESS
                        Chain.BinanceSmartChain -> Constants.DEX.PANCAKE_V3_POSITION_MANAGER_ADDRESS
                        Chain.SafeFourTestNet,
                        Chain.SafeFour -> Constants.DEX.SAFESWAP_V3_POSITION_MANAGER_ADDRESS
                        else -> Constants.DEX.PANCAKE_V3_POSITION_MANAGER_ADDRESS
                    }
                    // 获取当前 Gas 价格
                    val gasPrice = web3j.ethGasPrice().send().gasPrice

                    // 获取建议的 Gas 价格（使用较低的值）
                    val suggestedPrice = gasPrice.multiply(BigInteger.valueOf(80))
                        .divide(BigInteger.valueOf(100))  // 使用 80% 的价格


                    // 设置最低 Gas 价格（1 Gwei）
                    val minGasPrice = BigInteger.valueOf(5_000_000_0)
                    val value = if ((evmKit.chain == Chain.SafeFour || evmKit.chain == Chain.SafeFourTestNet) && !sendEvmData.transactionData.isBothErc) {
                        sendEvmData.transactionData.value
                    } else {
                        BigInteger.ZERO
                    }
                    Log.d("addLiquidity", "$suggestedPrice, $minGasPrice, $gasPrice, value=$value")
                    Log.e("addLiquidity", "data=${sendEvmData.transactionData.input.toHexString()}")

                    // 使用 ethCall 预检交易是否会 revert
                    val checkResult = web3j.ethEstimateGas(
                        org.web3j.protocol.core.methods.request.Transaction.createFunctionCallTransaction(
                            evmKitWrapper.evmKit.receiveAddress.hex,
                            null,
                            gasPrice,
                            null,
                            positionManagerAddress,
                            BigInteger.ZERO,
                            sendEvmData.transactionData.input.toHexString()
                        )
                    ).send()
                    if (checkResult.hasError()) {
                        Log.e("addLiquidity", "ethCall error=${checkResult.error.data}, ${checkResult.error.message}")
                        sendState = SendState.Failed(Exception(checkResult.error.message))
                        return@launch
                    }
                    val gasLimit =
                        checkResult.amountUsed.multiply(java.math.BigInteger.valueOf(6)).divide(java.math.BigInteger.valueOf(5))
//                    val gasLimit = BigInteger.valueOf(5_000_000)
                    Log.d("addLiquidity", "gasLimit=$gasLimit")

                    val gasProvider = StaticGasProvider(
                        gasPrice,  // 5 Gwei
                        gasLimit       // 3,000,000 gas limit
                    )
                    val positionManager = NonfungiblePositionManagerV3(
                        positionManagerAddress = positionManagerAddress,
                        web3j = web3j,
                        credentials = Credentials.create(evmKitWrapper.signer!!.privateKey.toString(16)),
                        gasProvider = gasProvider
                    )
                    val result = positionManager.mint(sendEvmData.transactionData.input.toHexString())
                    Log.e("addLiquidity", "result=$result")
                    withContext(Dispatchers.Main) {
                        if (result.success && result.transactionHash != null) {
                            sendState = SendState.Sent(result.transactionHash.toByteArray())
                            logger.info("success")
                        } else {
                            sendState = SendState.Failed(Exception("Failed"))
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
                        web3j, Credentials.create(evmKitWrapper.signer!!.privateKey.toString(16)),
                            routerAddress,
                        sendEvmData.transactionData.input.toHexString(),
                        value,
                        nonce.toBigInteger(),
                            gasPrice,
                        gasLimit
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
        disposable.clear()
        settingsService.clear()
    }

    private fun syncTxDataState(transaction: SendEvmSettingsService.Transaction? = null) {
        val transactionData = transaction?.transactionData ?: sendEvmData.transactionData
        txDataState = TxDataState(transactionData, sendEvmData.additionalInfo, evmKit.decorate(transactionData))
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
