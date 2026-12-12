package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import cash.z.ecc.android.sdk.ext.collectWith
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.entities.Address
import io.horizontalsystems.bankwallet.entities.toWalletKit
import io.horizontalsystems.bankwallet.modules.safe4.src20.approve.SRC20ApproveManager
import io.horizontalsystems.bankwallet.modules.send.evm.SendEvmData
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.ethereumkit.core.EthereumKit
import io.horizontalsystems.ethereumkit.models.TransactionData
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.managers.ConnectivityManager
import io.horizontalsystems.walletkit.core.providers.Translator
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.amount.SendAmountService
import io.horizontalsystems.walletkit.modules.send.evm.SendEvmAddressService
import io.horizontalsystems.walletkit.modules.xrate.XRateService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.apache.commons.lang3.StringUtils
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.datatypes.Function
import org.web3j.abi.datatypes.generated.Uint256
import org.web3j.utils.Numeric
import java.math.BigDecimal
import java.math.BigInteger
import java.text.SimpleDateFormat

class SRC20LinearLockSendViewModel(
    val tokenWallet: Wallet,
    private val amountService: SendAmountService,
    private val addressService: SendEvmAddressService,
    private val ethereumKit: EthereumKit,
    val coinMaxAllowedDecimals: Int,
    private val xRateService: XRateService,
    private val rpcBlockchainSafe4: RpcBlockchainSafe4,
    private val approveManager: SRC20ApproveManager,
    private val connectivityManager: ConnectivityManager,
) : ViewModelUiState<SRC20LinearLockModule.LockUiState>() {

    val fiatMaxAllowedDecimals = App.appConfigProvider.fiatDecimal
    var coinRate by mutableStateOf(xRateService.getRate(tokenWallet.token.coin.uid))
        private set

    private var amountState = amountService.stateFlow.value
    private var addressState = addressService.stateFlow.value
    private var lockedValue: BigDecimal? = null
    private var intervalMonth: String? = null
    private var lockTimes: Int? = null
    private var lockTips: String? = null
    private var startLockTime: Long = System.currentTimeMillis()
    private val format = SimpleDateFormat("yyyy-MM-dd")

    private var needApprove = false
    private var canApprove = false
    private var approveHint = R.string.Button_Approve
    private var approveError: String? = null

    val tokenContract: String
        get() = (tokenWallet.token.type as TokenType.Eip20).address

    init {
        amountService.stateFlow.collectWith(viewModelScope) {
            amountState = it
            onUpdateLineLock()
            refreshApproveState()
            emitState()
        }
        addressService.stateFlow.collectWith(viewModelScope) {
            addressState = it
            emitState()
        }
        approveManager.stateFlow.collectWith(viewModelScope) { state ->
            needApprove = state.needApprove
            canApprove = state.canApprove
            approveHint = state.hint
            approveError = state.error
            emitState()
        }
    }

    override fun createState() = SRC20LinearLockModule.LockUiState(
        sendEnable = amountState.canBeSend &&
            addressState.canBeSend &&
            (lockedValue ?: BigDecimal.ZERO) >= BigDecimal("0.01") &&
            lockTimes != null && lockTimes!! >= 1 &&
            intervalMonth != null && intervalMonth!! >= "1" &&
            !needApprove,
        availableBalance = amountState.availableBalance,
        amountCaution = amountState.amountCaution,
        fiatMaxAllowedDecimals = fiatMaxAllowedDecimals,
        times = lockTimes?.toString(),
        intervalMonth = intervalMonth,
        tips = lockTips,
        addressError = addressState.addressError,
        needApprove = needApprove,
        canApprove = canApprove,
        approveHint = approveHint,
        approveError = approveError,
    )

    fun receiveAddress(): String = ethereumKit.receiveAddress.hex

    fun hasConnection(): Boolean = connectivityManager.isConnected

    fun onEnterAmount(amount: BigDecimal?) {
        lockedValue = amount
        checkBalance()
        emitState()
    }

    fun onEnterLockTimes(times: String) {
        lockTimes = times.toIntOrNull()
        checkBalance()
        onUpdateLineLock()
        emitState()
    }

    fun onEnterLockInterval(interval: String) {
        intervalMonth = interval
        onUpdateLineLock()
        emitState()
    }

    fun onEnterAddress(address: Address?) {
        addressService.setAddress(address?.toWalletKit())
    }

    fun onEnterStartTime(time: Long) {
        startLockTime = time
        onUpdateLineLock()
        emitState()
    }

    fun approve() {
        val total = requiredTotalAmount() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            approveManager.approve(total)
        }
    }

    fun refreshApproveState() {
        val total = requiredTotalAmount() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            approveManager.checkNeedApprove(total)
        }
    }

    private fun toWei(amount: BigDecimal): BigInteger =
        amount.movePointRight(coinMaxAllowedDecimals).stripTrailingZeros().toBigInteger()

    private fun requiredTotalAmount(): BigInteger? {
        val perLock = lockedValue ?: return null
        val times = lockTimes ?: return null
        if (times < 1 || perLock <= BigDecimal.ZERO) return null
        return toWei(perLock.multiply(BigDecimal(times)))
    }

    private fun checkBalance() {
        val total = if (lockTimes != null && lockedValue != null) {
            lockedValue!!.multiply(BigDecimal("$lockTimes"))
        } else {
            lockedValue
        }
        amountService.setAmount(total)
    }

    private fun onUpdateLineLock() {
        try {
            if (StringUtils.isNotBlank(lockedValue?.toString())
                && lockTimes != null
                && StringUtils.isNotBlank(intervalMonth)
                && lockedValue!! > BigDecimal.ZERO
                && BigDecimal(lockTimes.toString()) > BigDecimal.ZERO
                && BigDecimal(intervalMonth) > BigDecimal.ZERO
                && amountState.amount != null
            ) {
                lockTips = Translator.getString(
                    R.string.Safe4_Line_Lock_Tips,
                    format.format(startLockTime),
                    intervalMonth!!,
                    lockedValue!!.toPlainString(),
                    lockTimes.toString(),
                    amountState.amount!!.toPlainString()
                )
            }
        } catch (_: Exception) {
        }
    }

    fun getSendData(): SendEvmData? {
        val perLock = lockedValue ?: return null
        val times = lockTimes ?: return null
        val interval = intervalMonth ?: return null
        val recipient = addressState.address?.hex ?: return null
        if (times < 1) return null

        val amountWei = toWei(perLock)
        val spaceDay = interval.toInt() * 30
        val startDay = ((startLockTime - System.currentTimeMillis()) / (1000L * 24 * 60 * 60))
            .toInt()
            .coerceAtLeast(0)
        // Calldata must target SRC20LockFactory.batchLock so confirm-page gas estimate succeeds.
        val input = encodeBatchLockArgs(
            token = tokenContract,
            to = recipient,
            amount = amountWei,
            times = times,
            spaceDay = spaceDay,
            startDay = startDay,
        )

        return SendEvmData(
            TransactionData(
                to = io.horizontalsystems.ethereumkit.models.Address(rpcBlockchainSafe4.SRC20LockContract),
                value = BigInteger.ZERO,
                input = input,
                isSRC20Lock = true,
                times = times,
                spaceDay = spaceDay,
                startDay = startDay,
            )
        )
    }

    private fun encodeBatchLockArgs(
        token: String,
        to: String,
        amount: BigInteger,
        times: Int,
        spaceDay: Int,
        startDay: Int,
    ): ByteArray {
        val function = Function(
            "batchLock",
            listOf(
                org.web3j.abi.datatypes.Address(token),
                org.web3j.abi.datatypes.Address(to),
                Uint256(amount),
                Uint256(times.toBigInteger()),
                Uint256(spaceDay.toBigInteger()),
                Uint256(startDay.toBigInteger()),
            ),
            emptyList()
        )
        return Numeric.hexStringToByteArray(FunctionEncoder.encode(function))
    }
}
