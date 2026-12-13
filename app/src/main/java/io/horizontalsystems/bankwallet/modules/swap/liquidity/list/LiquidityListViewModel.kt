package io.horizontalsystems.bankwallet.modules.swap.liquidity.list

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.AppLogger
import io.horizontalsystems.walletkit.core.HSCaution
import io.horizontalsystems.walletkit.core.IAccountManager
import io.horizontalsystems.walletkit.core.IAdapterManager
import io.horizontalsystems.walletkit.core.IWalletStorage
import io.horizontalsystems.walletkit.core.managers.MarketKitWrapper
import io.horizontalsystems.bankwallet.entities.ViewState
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.amount.AmountValidator
import io.horizontalsystems.bankwallet.modules.safe4.Safe4Module.getSafeChain
import io.horizontalsystems.bankwallet.modules.swap.SwapMainModule
import io.horizontalsystems.bankwallet.modules.swap.liquidity.LiquidityPair
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.BalanceOf
import io.horizontalsystems.walletkit.modules.swap.liquidity.util.Connect
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.Constants
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.MethodID
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.Name
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.PairAddressNonce
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.Token
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.TokenAmount
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.TotalSupply
import io.horizontalsystems.bankwallet.modules.swap.liquidity.util.TransactionContractSend
import io.horizontalsystems.core.SingleLiveEvent
import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.TokenEntity
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.managers.EvmKitWrapper
import io.horizontalsystems.walletkit.core.managers.getEvmKitManager
import io.horizontalsystems.walletkit.modules.send.SendResult
import io.horizontalsystems.walletkit.ui.compose.TranslatableString
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.datatypes.Address
import org.web3j.abi.datatypes.Bool
import org.web3j.abi.datatypes.Type
import org.web3j.abi.datatypes.generated.Bytes32
import org.web3j.abi.datatypes.generated.Uint128
import org.web3j.abi.datatypes.generated.Uint256
import org.web3j.abi.datatypes.generated.Uint8
import org.web3j.crypto.Credentials
import org.web3j.crypto.Sign
import org.web3j.crypto.StructuredDataEncoder
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.utils.Numeric
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode


class LiquidityListViewModel(
    private val accountManager: IAccountManager,
    private val storage: IWalletStorage,
    private val adapterManager: IAdapterManager,
    private val marketKit: MarketKitWrapper,
    private val liquidityViewItemFactory: LiquidityViewItemFactory
) : ViewModel() {

    val logger = AppLogger("LiquidityListViewModel")

    private val disposable = CompositeDisposable()

    private var liquidityItemsBSC = mutableListOf<LiquidityListModule.LiquidityItem>()
    private var liquidityItemsEth = mutableListOf<LiquidityListModule.LiquidityItem>()
    private var liquidityItemsSafe4 = mutableListOf<LiquidityListModule.LiquidityItem>()
    private var liquidityViewItemsBSC = listOf<LiquidityViewItem>()
    private var liquidityViewItemsEth = listOf<LiquidityViewItem>()
    private var liquidityViewItemsSafe4 = listOf<LiquidityViewItem>()

    // V3 position storage
    private var v3PositionItemsBSC = mutableListOf<LiquidityListModule.V3PositionItem>()
    private var v3PositionItemsEth = mutableListOf<LiquidityListModule.V3PositionItem>()
    private var v3PositionItemsSafe4 = mutableListOf<LiquidityListModule.V3PositionItem>()
    private var v3ViewItemsBSC = listOf<LiquidityViewItem>()
    private var v3ViewItemsEth = listOf<LiquidityViewItem>()
    private var v3ViewItemsSafe4 = listOf<LiquidityViewItem>()

    private var viewState: ViewState = ViewState.Loading
    private var isRefreshing = false
    /** True when at least one BSC/ETH/SAFE RPC query failed after retries. */
    private var queryFailed = false

    // Per-chain load flags: empty state only after the current tab's fetch finishes.
    private var v2ReadyBsc = false
    private var v2ReadyEth = false
    private var v2ReadySafe4 = false
    private var v3ReadyBsc = false
    private var v3ReadyEth = false
    private var v3ReadySafe4 = false

    private val amountValidator = AmountValidator()
    var amountCaution: HSCaution? = null
    private var inputRemoveAmount: BigDecimal? = null
    var tempItem: LiquidityViewItem? = null
    var tempIndex: Int? = null

    private var removePercent = 25
    var uiState by mutableStateOf(
        LiquidityUiState(
            liquidityViewItems = liquidityViewItemsBSC,
            viewState = viewState,
            true,
                removePercent
        )
    )
        private set

    val tabs = LiquidityListModule.Tab.values()
    var selectedTab by mutableStateOf(LiquidityListModule.Tab.SAFE4)
        private set

    val liquidityVersions = LiquidityListModule.LiquidityVersion.values()
    var selectedVersion by mutableStateOf(LiquidityListModule.LiquidityVersion.V2)
        private set

    fun onSelectVersion(version: LiquidityListModule.LiquidityVersion) {
        getLiquidityJob?.cancel()
        selectedVersion = version
        emitState()
    }

    private var web3jBsc = Connect.connect(Chain.BinanceSmartChain)
    private var web3jEth = Connect.connect(Chain.Ethereum)
    private var web3jSafe4 = Connect.connect(getSafeChain())

    val removeErrorMessage = SingleLiveEvent<String?>()
    val removeSuccessMessage = SingleLiveEvent<String>()
    val queryErrorMessage = SingleLiveEvent<String>()

    /** Bottom Hud status for remove-liquidity (Sending / Sent / Failed). */
    var removeSendResult by mutableStateOf<SendResult?>(null)
        private set

    fun clearRemoveSendResult() {
        removeSendResult = null
    }

    private fun postRemoveSending() {
        removeSendResult = SendResult.Sending
    }

    private fun postRemoveSuccess(txHash: String? = null) {
        removeSendResult = SendResult.Sent(txHash = txHash)
    }

    private fun postRemoveFailure(message: String?) {
        val text = message?.takeIf { it.isNotBlank() }
            ?: if (App.languageManager.currentLanguage == "zh") "移除失败" else "Remove Fail"
        removeSendResult = SendResult.Failed(HSCaution(TranslatableString.PlainString(text)))
    }

    private var amount = ""
    private var secondaryInfo: String = ""
    private var isEstimated = false
    private var isLoading = false
    private var amountEnabled = true
    private var validDecimals: Int = 0
    val state: SwapMainModule.SwapAmountInputState
        get() = SwapMainModule.SwapAmountInputState(
                    amount = amount,
                    secondaryInfo = secondaryInfo,
                    primaryPrefix = null,
                    validDecimals = validDecimals,
                    amountEnabled = amountEnabled,
                    dimAmount = isLoading && isEstimated,
                )

    private var getLiquidityJob: Job? = null

    private fun getWethAddress(chain: BlockchainType): String {
        val wethAddressHex = when (chain) {
            BlockchainType.Ethereum -> "0xC02aaA39b223FE8D0A0e5C4F27eAD9083C756Cc2"
            BlockchainType.Optimism -> "0x4200000000000000000000000000000000000006"
            BlockchainType.BinanceSmartChain -> "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c"
            BlockchainType.Polygon -> "0x0d500B1d8E8eF31E21C99d1Db9A6444d3ADf1270"
            BlockchainType.Avalanche -> "0xB31f66AA3C1e785363F0875A1B74E27b85FD66c7"
            BlockchainType.ArbitrumOne -> "0x82aF49447D8a07e3bd95BD0d56f35241523fBab1"
            BlockchainType.SafeFour -> "0x64c5aB0DFeCCe653751B463AFb05352085c5f2f9"
            else -> ""
        }
        return wethAddressHex
    }

    init {
        getAllLiquidity()
        getAllV3Liquidity()
    }

    fun onEnterAmount(amount: BigDecimal?, availableBalance: BigDecimal) {
        amountCaution = amountValidator.validate(
                coinAmount = amount,
                coinCode = "",
                availableBalance = availableBalance,
                leaveSomeBalanceForFee = false
        )
        inputRemoveAmount = amount
        emitState()
    }

    fun reset() {
        amountCaution = null
        inputRemoveAmount = null
        removeSendResult = null
        emitState()
    }

    fun setRemovePercent(percent: Int) {
        removePercent = percent
        emitState()
    }

    fun refresh() {
        getAllLiquidity()
        getAllV3Liquidity()
    }

    private fun loadTokenEntities(uids: List<String>, type: String): List<TokenEntity> {
        return marketKit.getTokenEntity(uids, type)
    }

    fun onSelect(tab: LiquidityListModule.Tab) {
        getLiquidityJob?.cancel()
        selectedTab = tab
//        web3j = Connect.connect(!isSelectBSC())
//        liquidityViewItemsBSC = listOf()
//        refresh()
        emitState()
    }

    fun getAddLiquidityToken(): io.horizontalsystems.marketkit.models.Token? {
        val blockchainType = when (selectedTab) {
            LiquidityListModule.Tab.BSC -> BlockchainType.BinanceSmartChain
            LiquidityListModule.Tab.ETH -> BlockchainType.Ethereum
            LiquidityListModule.Tab.SAFE4 -> BlockchainType.SafeFour
        }
        return accountManager.activeAccount?.let { account ->
            storage.wallets(account).firstOrNull { wallet ->
                wallet.token.blockchainType == blockchainType
                    && wallet.token.coin.code != "Cake-LP"
                    && wallet.token.coin.code != "UNI-V2"
                    && (blockchainType != BlockchainType.SafeFour || wallet.token.type !is TokenType.Native)
            }?.token
        }
    }

    private fun getAllLiquidity() {
        resetV2ReadyFlags()
        viewState = ViewState.Loading
        val activeWallets = accountManager.activeAccount?.let {
            storage.wallets(it).filter {
                    it.token.blockchainType is BlockchainType.BinanceSmartChain
                            && it.token.coin.code != "Cake-LP"
            }
        } ?: listOf()
        val activeETHWallets = accountManager.activeAccount?.let {
            storage.wallets(it).filter {
                    it.token.blockchainType is BlockchainType.Ethereum
                            && it.token.coin.code != "UNI-V2"
            }
        } ?: listOf()
        val activeSafe4Wallets = accountManager.activeAccount?.let {
            storage.wallets(it).filter {
                    it.token.blockchainType is BlockchainType.SafeFour
                            && it.token.coin.code != "UNI-V2"
            }
        } ?: listOf()
        if (activeWallets.isEmpty() && activeETHWallets.isEmpty() && activeSafe4Wallets.isEmpty()) {
            v2ReadyBsc = true
            v2ReadyEth = true
            v2ReadySafe4 = true
            isRefreshing = false
            emitState()
            return
        }
        val uids = activeWallets.map { it.coin.uid }
        val uidsEth = activeETHWallets.map { it.coin.uid }
        val uidsSafe4 = activeSafe4Wallets.map { it.coin.uid }
        val tokenEntityList = loadTokenEntities(uids,"binance-smart-chain")
        val ethTokenEntityList = loadTokenEntities(uidsEth,"ethereum")
        val customSafe4Entity = activeSafe4Wallets.filter { it.coin.uid.startsWith("custom-safe4-coin") }
            .map {
                val values = it.token.type.values
                TokenEntity(it.coin.uid, "safe4-coin", values.type, it.decimal, values.reference)
            }
        val safe4TokenEntityList = loadTokenEntities(uidsSafe4,"safe4-coin") + customSafe4Entity

        liquidityItemsBSC.clear()
        liquidityItemsEth.clear()
        liquidityItemsSafe4.clear()
        /*getLiquidityJob = */viewModelScope.launch(Dispatchers.IO) {
            isRefreshing = true
            queryFailed = false
            emitState()
            var requestError = false
            val list = mutableListOf<LiquidityViewItem>()
            val listEth = mutableListOf<LiquidityViewItem>()
            val listSafe4 = mutableListOf<LiquidityViewItem>()

            // Load Safe4 first: default tab is SAFE4; don't block on BSC/ETH RPC.
            getAllPair(activeSafe4Wallets).forEach { pair ->
                val tokenEntityA = resolveTokenAddress(pair.first, safe4TokenEntityList)
                val tokenEntityB = resolveTokenAddress(pair.second, safe4TokenEntityList)
                if (tokenEntityA.isNotEmpty() && tokenEntityB.isNotEmpty()) {
                    try {
                        retryIO(
                            maxRetries = 3,
                            tag = "V2-Safe4-${pair.first.coin.code}/${pair.second.coin.code}",
                            tab = LiquidityListModule.Tab.SAFE4
                        ) {
                            getLiquidity(pair.first, tokenEntityA, pair.second, tokenEntityB, LiquidityListModule.Tab.SAFE4)
                        }?.let {
                            liquidityItemsSafe4.add(it)
                            listSafe4.add(liquidityViewItemFactory.viewItem(it))
                        }
                    } catch (e: Exception) {
                        if (isNetworkError(e)) requestError = true
                        Log.e("LiquidityListVM", "V2 Safe4 ${pair.first.coin.code}/${pair.second.coin.code} failed: ${e.message}")
                    }
                }
            }
            liquidityViewItemsSafe4 = listSafe4.toList()
            v2ReadySafe4 = true
            emitState()

            getAllPair(activeWallets).forEach { pair ->
                val tokenEntityA = resolveTokenAddress(pair.first, tokenEntityList)
                val tokenEntityB = resolveTokenAddress(pair.second, tokenEntityList)
                if (tokenEntityA.isNotEmpty() && tokenEntityB.isNotEmpty()) {
                    try {
                        retryIO(
                            maxRetries = 3,
                            tag = "V2-BSC-${pair.first.coin.code}/${pair.second.coin.code}",
                            tab = LiquidityListModule.Tab.BSC
                        ) {
                            getLiquidity(pair.first, tokenEntityA, pair.second, tokenEntityB, LiquidityListModule.Tab.BSC)
                        }?.let {
                            liquidityItemsBSC.add(it)
                            list.add(liquidityViewItemFactory.viewItem(it))
                        }
                    } catch (e: Exception) {
                        if (isNetworkError(e)) requestError = true
                        Log.e("LiquidityListVM", "V2 BSC ${pair.first.coin.code}/${pair.second.coin.code} failed: ${e.message}")
                    }
                }
            }
            liquidityViewItemsBSC = list.toList()
            v2ReadyBsc = true
            emitState()

            getAllPair(activeETHWallets).forEach { pair ->
                val tokenEntityA = resolveTokenAddress(pair.first, ethTokenEntityList)
                val tokenEntityB = resolveTokenAddress(pair.second, ethTokenEntityList)
                if (tokenEntityA.isNotEmpty() && tokenEntityB.isNotEmpty()) {
                    try {
                        retryIO(
                            maxRetries = 3,
                            tag = "V2-ETH-${pair.first.coin.code}/${pair.second.coin.code}",
                            tab = LiquidityListModule.Tab.ETH
                        ) {
                            getLiquidity(pair.first, tokenEntityA, pair.second, tokenEntityB, LiquidityListModule.Tab.ETH)
                        }?.let {
                            liquidityItemsEth.add(it)
                            listEth.add(liquidityViewItemFactory.viewItem(it))
                        }
                    } catch (e: Exception) {
                        if (isNetworkError(e)) requestError = true
                        Log.e("LiquidityListVM", "V2 ETH ${pair.first.coin.code}/${pair.second.coin.code} failed: ${e.message}")
                    }
                }
            }
            if (requestError) {
                queryFailed = true
                Log.w("LiquidityListVM", "Some V2 liquidity pairs failed after all retries")
                val msg = if (App.languageManager.currentLanguage == "zh") {
                    "部分流动性查询失败，请下拉刷新重试"
                } else {
                    "Some liquidity queries failed. Pull to refresh."
                }
                withContext(Dispatchers.Main) {
                    queryErrorMessage.value = msg
                }
            }
            liquidityViewItemsEth = listEth.toList()
            v2ReadyEth = true
            isRefreshing = false
            emitState()
         }
    }

    private fun resolveTokenAddress(wallet: Wallet, entities: List<TokenEntity>): String {
        when (val type = wallet.token.type) {
            is TokenType.Eip20 -> return type.address
            is TokenType.Native -> return getWethAddress(wallet.token.blockchain.type)
            else -> Unit
        }
        val reference = entities.find { it.coinUid == wallet.coin.uid }?.reference
        return if (reference.isNullOrEmpty()) {
            getWethAddress(wallet.token.blockchain.type)
        } else {
            reference
        }
    }



    private fun getAllPair(activeWallets: List<Wallet>): List<Pair<Wallet, Wallet>> {
        val pairs = mutableListOf<Pair<Wallet, Wallet>>()
        for (i in activeWallets.indices) {
            for (j in i + 1 until activeWallets.size) {
                pairs.add(Pair(activeWallets[i], activeWallets[j]))
            }
        }
        return pairs
    }

    private fun receiveAddressForWallet(wallet: Wallet, selectTab: LiquidityListModule.Tab): String? {
        adapterManager.getReceiveAdapterForWallet(wallet)?.receiveAddress?.let { return it }
        val account = accountManager.activeAccount ?: return null
        val blockchainType = when (selectTab) {
            LiquidityListModule.Tab.BSC -> BlockchainType.BinanceSmartChain
            LiquidityListModule.Tab.ETH -> BlockchainType.Ethereum
            LiquidityListModule.Tab.SAFE4 -> BlockchainType.SafeFour
        }
        return try {
            App.evmBlockchainManager
                .getEvmKitManager(blockchainType)
                .getEvmKitWrapper(account, blockchainType)
                .evmKit
                .receiveAddress
                .eip55
        } catch (e: Exception) {
            Log.w("LiquidityListVM", "receiveAddress fallback failed: ${e.message}")
            null
        }
    }

    private fun getLiquidity(walletA: Wallet, tokenAAddress: String, walletB: Wallet, tokenBAddress: String, selectTab: LiquidityListModule.Tab): LiquidityListModule.LiquidityItem? {
        val receiveAddress = receiveAddressForWallet(walletA, selectTab) ?: return null
        val tokenA = Token(
            tokenAAddress,
            walletA.coin.name,
            walletA.coin.code,
            walletA.decimal
        )
        val tokenB = Token(
            tokenBAddress,
            walletB.coin.name,
            walletB.coin.code,
            walletB.decimal
        )
        val web3j = getWeb3j(selectTab)
        val pair = LiquidityPair.getPairReservesForPancakeSwap(web3j, tokenA, tokenB, getChain(selectTab)) ?: return null

        val pairAddress = pair.get(0) as String
        val token0 = pair.get(1) as Token
        val token1 = pair.get(2) as Token
        val isChange = !token0.address.equals(tokenAAddress, ignoreCase = true)

        val r0: BigInteger = pair[3] as BigInteger
        val r1: BigInteger = pair[4] as BigInteger

        // 查询 流动性代币的数量
        val poolTokenTotalSupply = TotalSupply.getTotalSupply(web3j, pairAddress)
        // 查询 当前用户拥有的流动性代币数量
        val balanceOfAccount = BalanceOf.balanceOf(web3j, pairAddress, receiveAddress)
        Log.d("Pool Token TotalSupply = {}", "$poolTokenTotalSupply")
        Log.d("BalanceOf {} = {}", "$receiveAddress, $balanceOfAccount")
        // 计算用户在池子中的流动性占比
        var shareRate = BigDecimal(balanceOfAccount).divide(
            BigDecimal(poolTokenTotalSupply), 18, RoundingMode.DOWN
        )

        Log.d(
            "用户流动性占比:{}",
            shareRate.toString() + "%"
        )
        val pooledR0Amount = TokenAmount.toBigDecimal(
            token0,
            r0, token0.decimals
        ).multiply(shareRate)
        val pooledR1Amount = TokenAmount.toBigDecimal(
            token1,
            r1, token1.decimals
        ).multiply(shareRate)

        // 没有添加流动性
        if (balanceOfAccount.equals(BigInteger.ZERO))   return null
        // Keep walletA/addressA (and B) aligned with pair token0/token1 order.
        // Mismatched decimals (e.g. ETH USDT=6 vs WETH=18) break remove minAmounts.
        return LiquidityListModule.LiquidityItem(
                if (isChange) walletB else walletA,
                if (isChange) walletA else walletB,
                if (isChange) tokenBAddress else tokenAAddress,
                if (isChange) tokenAAddress else tokenBAddress,
                pooledR0Amount,
                pooledR1Amount,
                balanceOfAccount,
                shareRate.multiply(BigDecimal("100")),
                poolTokenTotalSupply
            )
    }

    private fun emitState() {
        viewState = if (isCurrentTabReady()) ViewState.Success else ViewState.Loading
        val newUiState = LiquidityUiState(
            liquidityViewItems = viewItems(),
            viewState = viewState,
            isRefreshing = isRefreshing,
            removePercent,
            amountCaution = amountCaution,
            queryFailed = queryFailed
        )

        viewModelScope.launch {
            uiState = newUiState
        }
    }

    private fun getWeb3j(selectTab: LiquidityListModule.Tab): Web3j {
        return when(selectTab) {
            LiquidityListModule.Tab.BSC -> web3jBsc
            LiquidityListModule.Tab.ETH -> web3jEth
            LiquidityListModule.Tab.SAFE4 -> web3jSafe4
        }
    }

    private fun reconnectWeb3j(selectTab: LiquidityListModule.Tab) {
        when (selectTab) {
            LiquidityListModule.Tab.BSC -> {
                try { web3jBsc.shutdown() } catch (_: Exception) {}
                web3jBsc = Connect.reconnect(Chain.BinanceSmartChain)
            }
            LiquidityListModule.Tab.ETH -> {
                try { web3jEth.shutdown() } catch (_: Exception) {}
                web3jEth = Connect.reconnect(Chain.Ethereum)
            }
            LiquidityListModule.Tab.SAFE4 -> {
                try { web3jSafe4.shutdown() } catch (_: Exception) {}
                web3jSafe4 = Connect.reconnect(getSafeChain())
            }
        }
    }

    private fun getRouter(selectTab: LiquidityListModule.Tab): String {
        return when(selectTab) {
            LiquidityListModule.Tab.BSC -> Constants.DEX.PANCAKE_V2_ROUTER_ADDRESS
            LiquidityListModule.Tab.ETH -> Constants.DEX.UNISWAP_V2_ROUTER_ADDRESS
            LiquidityListModule.Tab.SAFE4 -> Constants.DEX.SAFESWAP_SAFE4_V2_ROUTER_ADDRESS
        }
    }

    private fun getChain(selectTab: LiquidityListModule.Tab): Chain {
        return when(selectTab) {
            LiquidityListModule.Tab.BSC -> Chain.BinanceSmartChain
            LiquidityListModule.Tab.ETH -> Chain.Ethereum
            LiquidityListModule.Tab.SAFE4 -> getSafeChain()
        }
    }

    private fun viewItems(): List<LiquidityViewItem> {
        return when (selectedVersion) {
            LiquidityListModule.LiquidityVersion.V2 -> when (selectedTab) {
                LiquidityListModule.Tab.BSC -> liquidityViewItemsBSC
                LiquidityListModule.Tab.ETH -> liquidityViewItemsEth
                LiquidityListModule.Tab.SAFE4 -> liquidityViewItemsSafe4
            }
            LiquidityListModule.LiquidityVersion.V3 -> when (selectedTab) {
                LiquidityListModule.Tab.BSC -> v3ViewItemsBSC
                LiquidityListModule.Tab.ETH -> v3ViewItemsEth
                LiquidityListModule.Tab.SAFE4 -> v3ViewItemsSafe4
            }
        }
    }

    private fun isCurrentTabReady(): Boolean {
        return when (selectedVersion) {
            LiquidityListModule.LiquidityVersion.V2 -> when (selectedTab) {
                LiquidityListModule.Tab.BSC -> v2ReadyBsc
                LiquidityListModule.Tab.ETH -> v2ReadyEth
                LiquidityListModule.Tab.SAFE4 -> v2ReadySafe4
            }
            LiquidityListModule.LiquidityVersion.V3 -> when (selectedTab) {
                LiquidityListModule.Tab.BSC -> v3ReadyBsc
                LiquidityListModule.Tab.ETH -> v3ReadyEth
                LiquidityListModule.Tab.SAFE4 -> v3ReadySafe4
            }
        }
    }

    private fun resetV2ReadyFlags() {
        v2ReadyBsc = false
        v2ReadyEth = false
        v2ReadySafe4 = false
    }

    private fun resetV3ReadyFlags() {
        v3ReadyBsc = false
        v3ReadyEth = false
        v3ReadySafe4 = false
    }

    private fun removeItem(removeIndex: Int) {
        val list = mutableListOf<LiquidityViewItem>()

        if (selectedVersion == LiquidityListModule.LiquidityVersion.V2) {
            when (selectedTab) {
                LiquidityListModule.Tab.BSC -> {
                    liquidityViewItemsBSC.forEachIndexed { index, liquidityViewItem ->
                        if (removeIndex != index) list.add(liquidityViewItem)
                    }
                    liquidityViewItemsBSC = list
                }
                LiquidityListModule.Tab.ETH -> {
                    liquidityViewItemsEth.forEachIndexed { index, liquidityViewItem ->
                        if (removeIndex != index) list.add(liquidityViewItem)
                    }
                    liquidityViewItemsEth = list
                }
                LiquidityListModule.Tab.SAFE4 -> {
                    liquidityViewItemsSafe4.forEachIndexed { index, liquidityViewItem ->
                        if (removeIndex != index) list.add(liquidityViewItem)
                    }
                    liquidityViewItemsSafe4 = list
                }
            }
        } else {
            // V3
            when (selectedTab) {
                LiquidityListModule.Tab.BSC -> {
                    v3ViewItemsBSC.forEachIndexed { index, liquidityViewItem ->
                        if (removeIndex != index) list.add(liquidityViewItem)
                    }
                    v3ViewItemsBSC = list
                }
                LiquidityListModule.Tab.ETH -> {
                    v3ViewItemsEth.forEachIndexed { index, liquidityViewItem ->
                        if (removeIndex != index) list.add(liquidityViewItem)
                    }
                    v3ViewItemsEth = list
                }
                LiquidityListModule.Tab.SAFE4 -> {
                    v3ViewItemsSafe4.forEachIndexed { index, liquidityViewItem ->
                        if (removeIndex != index) list.add(liquidityViewItem)
                    }
                    v3ViewItemsSafe4 = list
                }
            }
        }
        emitState()
    }

    private fun getAllV3Liquidity() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                resetV3ReadyFlags()
                emitState()
                val account = accountManager.activeAccount
                if (account == null) {
                    v3ReadyBsc = true
                    v3ReadyEth = true
                    v3ReadySafe4 = true
                    emitState()
                    return@launch
                }

                // Get wallets per chain (same filter as V2)
                val activeBSCWallets = storage.wallets(account).filter {
                    it.token.blockchainType is BlockchainType.BinanceSmartChain &&
                            it.token.coin.code != "Cake-LP"
                }
                val activeETHWallets = storage.wallets(account).filter {
                    it.token.blockchainType is BlockchainType.Ethereum &&
                            it.token.coin.code != "UNI-V2"
                }
                val activeSafe4Wallets = storage.wallets(account).filter {
                    it.token.blockchainType is BlockchainType.SafeFour &&
                            it.token.coin.code != "UNI-V2"
                }

                // Build TokenEntity lists (same pattern as V2)
                val uidsBSC = activeBSCWallets.map { it.coin.uid }
                val uidsETH = activeETHWallets.map { it.coin.uid }
                val uidsSafe4 = activeSafe4Wallets.map { it.coin.uid }
                val bscTokenEntities = loadTokenEntities(uidsBSC, "binance-smart-chain")
                val ethTokenEntities = loadTokenEntities(uidsETH, "ethereum")
                val customSafe4Entity = activeSafe4Wallets.filter { it.coin.uid.startsWith("custom-safe4-coin") }
                    .map {
                        val values = it.token.type.values
                        TokenEntity(it.coin.uid, "safe4-coin", values.type, it.decimal, values.reference)
                    }
                val safe4TokenEntities = loadTokenEntities(uidsSafe4, "safe4-coin") + customSafe4Entity

                val bscWalletsByAddress = buildAddressWalletMap(bscTokenEntities, activeBSCWallets)
                val ethWalletsByAddress = buildAddressWalletMap(ethTokenEntities, activeETHWallets)
                val safe4WalletsByAddress = buildAddressWalletMap(safe4TokenEntities, activeSafe4Wallets)

                // BSC V3 positions
                try {
                    val bscPositions = retryIO(
                        maxRetries = 3,
                        tag = "BSC-V3-query",
                        tab = LiquidityListModule.Tab.BSC
                    ) {
                        queryV3Positions(web3jBsc, LiquidityListModule.Tab.BSC)
                    }
                    v3PositionItemsBSC.clear()
                    bscPositions.forEach { pos ->
                        val walletA = bscWalletsByAddress[pos.token0Address.lowercase()]
                        val walletB = bscWalletsByAddress[pos.token1Address.lowercase()]
                        if (walletA != null && walletB != null) {
                            val tokenAmounts = retryIO(
                                maxRetries = 2,
                                baseDelayMs = 1000,
                                tag = "BSC-V3-amounts",
                                tab = LiquidityListModule.Tab.BSC
                            ) {
                                computeV3Amounts(web3jBsc, pos, walletA.decimal, walletB.decimal, Chain.BinanceSmartChain)
                            }
                            v3PositionItemsBSC.add(buildV3PositionItem(pos, walletA, walletB, tokenAmounts.first, tokenAmounts.second))
                        }
                    }
                    v3ViewItemsBSC = v3PositionItemsBSC.map { liquidityViewItemFactory.viewItemV3(it) }
                } catch (e: Exception) {
                    if (isNetworkError(e)) queryFailed = true
                    Log.e("LiquidityListVM", "Error querying BSC V3: ${e.message}")
                } finally {
                    v3ReadyBsc = true
                    emitState()
                }

                // ETH V3 positions
                try {
                    val ethPositions = retryIO(
                        maxRetries = 3,
                        tag = "ETH-V3-query",
                        tab = LiquidityListModule.Tab.ETH
                    ) {
                        queryV3Positions(web3jEth, LiquidityListModule.Tab.ETH)
                    }
                    v3PositionItemsEth.clear()
                    ethPositions.forEach { pos ->
                        val walletA = ethWalletsByAddress[pos.token0Address.lowercase()]
                        val walletB = ethWalletsByAddress[pos.token1Address.lowercase()]
                        if (walletA != null && walletB != null) {
                            val tokenAmounts = retryIO(
                                maxRetries = 2,
                                baseDelayMs = 1000,
                                tag = "ETH-V3-amounts",
                                tab = LiquidityListModule.Tab.ETH
                            ) {
                                computeV3Amounts(web3jEth, pos, walletA.decimal, walletB.decimal, Chain.Ethereum)
                            }
                            v3PositionItemsEth.add(buildV3PositionItem(pos, walletA, walletB, tokenAmounts.first, tokenAmounts.second))
                        }
                    }
                    v3ViewItemsEth = v3PositionItemsEth.map { liquidityViewItemFactory.viewItemV3(it) }
                } catch (e: Exception) {
                    if (isNetworkError(e)) queryFailed = true
                    Log.e("LiquidityListVM", "Error querying ETH V3: ${e.message}")
                } finally {
                    v3ReadyEth = true
                    emitState()
                }

                // Safe4 V3 not enabled yet — mark ready so the tab is not stuck on Loading.
                v3ReadySafe4 = true
                emitState()
            } catch (e: Exception) {
                Log.e("LiquidityListVM", "Error in getAllV3Liquidity: ${e.message}")
                v3ReadyBsc = true
                v3ReadyEth = true
                v3ReadySafe4 = true
                emitState()
            }
        }
    }

    /**
     * Build a lowercase-address → Wallet map from TokenEntity list + original wallet list.
     * Matches by coinUid: TokenEntity.coinUid → Wallet.coin.uid,
     * then maps TokenEntity.reference (hex address) → Wallet.
     */
    private fun buildAddressWalletMap(
        tokenEntities: List<TokenEntity>,
        wallets: List<Wallet>
    ): Map<String, Wallet> {
        val map = mutableMapOf<String, Wallet>()
        val wethAddress = wallets.firstOrNull()?.let { getWethAddress(it.token.blockchain.type)?.lowercase() }

        tokenEntities.forEach { entity ->
            val wallet = wallets.firstOrNull { it.coin.uid == entity.coinUid }
            if (wallet != null) {
                val reference = entity.reference
                if (!reference.isNullOrBlank()) {
                    val refLower = reference.lowercase()
                    map[refLower] = wallet
                    // Only map WETH address when this wallet's token IS the native wrapped token
                    if (refLower == wethAddress) {
                        map[wethAddress!!] = wallet
                    }
                }
            }
        }
        // Also add any custom tokens that might not have a TokenEntity
        wallets.filter { it.coin.uid.startsWith("custom-") }.forEach { wallet ->
            val address = when (val type = wallet.token.type) {
                is TokenType.Eip20 -> type.address
                else -> type.values.reference
            }
            if (address.isNotBlank()) {
                map[address.lowercase()] = wallet
            }
        }
        // Native / EIP20 wallets from token type (covers missing TokenEntity rows)
        wallets.forEach { wallet ->
            when (val type = wallet.token.type) {
                is TokenType.Eip20 -> map[type.address.lowercase()] = wallet
                is TokenType.Native -> wethAddress?.let { map[it] = wallet }
                else -> Unit
            }
        }
        return map
    }

    /**
     * Retry an IO operation with exponential backoff.
     * Non-network errors (e.g. missing pool decode) are not retried.
     * On network failure, rotates to the next RPC endpoint when [tab] is set.
     */
    private suspend fun <T> retryIO(
        maxRetries: Int = 3,
        baseDelayMs: Long = 1500,
        tag: String = "retryIO",
        tab: LiquidityListModule.Tab? = null,
        block: () -> T
    ): T {
        var lastException: Exception? = null
        for (attempt in 1..maxRetries) {
            try {
                return block()
            } catch (e: Exception) {
                lastException = e
                if (!isNetworkError(e) || attempt >= maxRetries) {
                    throw e
                }
                tab?.let { reconnectWeb3j(it) }
                val waitMs = baseDelayMs * attempt
                Log.w(tag, "Attempt $attempt/$maxRetries failed: ${e.message}, retrying in ${waitMs}ms")
                delay(waitMs)
            }
        }
        throw lastException!!
    }

    private fun isNetworkError(e: Throwable): Boolean {
        var cur: Throwable? = e
        while (cur != null) {
            when (cur) {
                is java.io.IOException,
                is java.net.SocketTimeoutException,
                is java.net.UnknownHostException,
                is java.net.ConnectException,
                is java.util.concurrent.TimeoutException -> return true
            }
            val msg = cur.message?.lowercase().orEmpty()
            if (msg.contains("timeout") ||
                msg.contains("unable to resolve") ||
                msg.contains("failed to connect") ||
                msg.contains("connection reset") ||
                msg.contains("connection refused") ||
                msg.contains("ssl") ||
                msg.contains("503") ||
                msg.contains("502") ||
                msg.contains("429") ||
                msg.contains("rate limit")
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    /**
     * Compute actual token amounts for a V3 position by querying the pool's slot0.
     */
    private fun computeV3Amounts(
        web3j: Web3j,
        pos: V3PositionData,
        decimals0: Int,
        decimals1: Int,
        chain: Chain
    ): Pair<BigDecimal, BigDecimal> {
        return try {
            val poolAddress = LiquidityV3Utils.getPool(web3j, pos.token0Address, pos.token1Address, pos.fee, chain)
                ?: return Pair(BigDecimal.ZERO, BigDecimal.ZERO)
            val slot0 = LiquidityV3Utils.slot0(web3j, poolAddress)
                ?: return Pair(BigDecimal.ZERO, BigDecimal.ZERO)
            LiquidityV3Utils.calculateTokenAmountsFromLiquidity(
                liquidity = pos.liquidity,
                tickLower = pos.tickLower,
                tickUpper = pos.tickUpper,
                sqrtPriceX96 = slot0.sqrtPriceX96,
                token0Decimals = decimals0,
                token1Decimals = decimals1
            )
        } catch (e: Exception) {
            Log.e("LiquidityListVM", "Error computing V3 amounts for ${pos.tokenId}: ${e.message}")
            Pair(BigDecimal.ZERO, BigDecimal.ZERO)
        }
    }

    private fun buildV3PositionItem(
        pos: V3PositionData,
        walletA: Wallet,
        walletB: Wallet,
        token0Amount: BigDecimal,
        token1Amount: BigDecimal
    ): LiquidityListModule.V3PositionItem {
        return LiquidityListModule.V3PositionItem(
            tokenId = pos.tokenId,
            walletA = walletA,
            walletB = walletB,
            addressA = pos.token0Address,
            addressB = pos.token1Address,
            fee = pos.fee,
            tickLower = pos.tickLower,
            tickUpper = pos.tickUpper,
            liquidity = pos.liquidity,
            token0Amount = token0Amount,
            token1Amount = token1Amount,
            tokensOwed0 = pos.tokensOwed0,
            tokensOwed1 = pos.tokensOwed1,
            token0Decimals = walletA.decimal,
            token1Decimals = walletB.decimal
        )
    }

    private fun getActiveWallets(blockchainType: BlockchainType): List<Wallet> {
        return accountManager.activeAccount?.let {
            storage.wallets(it).filter { w ->
                w.token.blockchainType == blockchainType &&
                        w.token.coin.code != "Cake-LP" &&
                        w.token.coin.code != "UNI-V2"
            }
        } ?: listOf()
    }

    private fun queryV3Positions(web3j: Web3j, tab: LiquidityListModule.Tab): List<V3PositionData> {
        val chain = getChain(tab)
        val activeWallets = getActiveWallets(
            when (tab) {
                LiquidityListModule.Tab.BSC -> BlockchainType.BinanceSmartChain
                LiquidityListModule.Tab.ETH -> BlockchainType.Ethereum
                LiquidityListModule.Tab.SAFE4 -> BlockchainType.SafeFour
            }
        )
        if (activeWallets.isEmpty()) return emptyList()

        val adapter = adapterManager.getReceiveAdapterForWallet(activeWallets.first()) ?: return emptyList()
        val ownerAddress = adapter.receiveAddress

        val balance = LiquidityV3Utils.balanceOf(web3j, ownerAddress, chain)
        if (balance == BigInteger.ZERO) return emptyList()

        val positions = mutableListOf<V3PositionData>()
        val count = balance.toInt()
        Log.d("LiquidityListVM", "Querying $count V3 positions for $ownerAddress, balance=$balance")
        for (i in 0 until count) {
            try {
                val tokenId = LiquidityV3Utils.tokenOfOwnerByIndex(web3j, ownerAddress, BigInteger.valueOf(i.toLong()), chain)
                if (tokenId != BigInteger.ZERO) {
                    LiquidityV3Utils.positions(web3j, tokenId, chain)?.let { positions.add(it) }
                }
            } catch (e: Exception) {
                Log.e("LiquidityListVM", "Error querying position index $i: ${e.message}")
            }
        }
        return positions
    }

    fun removeV3Liquidity(index: Int, item: LiquidityViewItem) {
        if (amountCaution != null) return
        if (!item.isV3 || item.tokenId == null) return
        if (removeSendResult is SendResult.Sending) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                withContext(Dispatchers.Main) { postRemoveSending() }
                val evmKitWrapper = App.evmBlockchainManager.getEvmKitManager(
                    item.walletA.token.blockchainType
                ).evmKitWrapper
                if (evmKitWrapper == null) {
                    withContext(Dispatchers.Main) { postRemoveFailure(null) }
                    return@launch
                }

                val chain = getChain(selectedTab)
                val positionManager = LiquidityV3Utils.getPositionManager(chain)
                val web3j = getWeb3j(selectedTab)
                val recipient = evmKitWrapper.evmKit.receiveAddress.hex

                // Get position details again to ensure latest state
                val positionData = LiquidityV3Utils.positions(web3j, item.tokenId, chain)
                if (positionData == null) {
                    withContext(Dispatchers.Main) { postRemoveFailure(null) }
                    return@launch
                }

                val removePercentDecimal = BigDecimal(removePercent).divide(BigDecimal("100"), 4, RoundingMode.DOWN)
                val liquidityToRemove = BigDecimal(positionData.liquidity).multiply(removePercentDecimal).toBigInteger()

                // 上次 collect 失败时流动性可能已经减完，仓位只剩 tokensOwed 待提取：
                // 这种情况也要继续走 collect，不能直接返回
                val hasTokensOwed =
                    positionData.tokensOwed0.signum() > 0 || positionData.tokensOwed1.signum() > 0
                if (liquidityToRemove == BigInteger.ZERO && !hasTokensOwed) {
                    withContext(Dispatchers.Main) { postRemoveFailure(null) }
                    return@launch
                }

                val deadline = Constants.getDeadLine()

                // Build decreaseLiquidity function call
                // function decreaseLiquidity(DecreaseLiquidityParams calldata params) 
                // struct DecreaseLiquidityParams { uint256 tokenId; uint128 liquidity; uint256 amount0Min; uint256 amount1Min; uint256 deadline; }
                val inputParameters: MutableList<org.web3j.abi.datatypes.Type<*>> = mutableListOf()
                inputParameters.add(Uint256(item.tokenId))
                inputParameters.add(Uint128(liquidityToRemove))
                inputParameters.add(Uint256(BigInteger.ZERO))  // amount0Min
                inputParameters.add(Uint256(BigInteger.ZERO))  // amount1Min
                inputParameters.add(Uint256(deadline))

                val decreaseEncode = FunctionEncoder.encode(
                    MethodID.generate("decreaseLiquidity((uint256,uint128,uint256,uint256,uint256))"),
                    inputParameters
                )

                val credentials = credentialsFromSigner(evmKitWrapper)
                val chainId = chain.id.toLong()
                val gasPrice = web3j.ethGasPrice().send().gasPrice
                var nonce = web3j.ethGetTransactionCount(recipient, DefaultBlockParameterName.LATEST)
                    .send().transactionCount

                val failText = if (App.languageManager.currentLanguage == "zh") {
                    "V3移除失败"
                } else {
                    "V3 Remove Fail"
                }

                // 第一步：decreaseLiquidity 只是把这个仓位里的数量减掉。
                // 代币不会自动转账，而是记在仓位的 tokensOwed 上，必须再 collect 才会到账
                if (liquidityToRemove > BigInteger.ZERO) {
                    val decreaseHash = TransactionContractSend.send(
                        web3j,
                        credentials,
                        positionManager,
                        decreaseEncode,
                        BigInteger.ZERO,
                        nonce,
                        gasPrice,
                        BigInteger("500000"),
                        chainId,
                    )
                    Log.i("V3Remove", "decreaseLiquidity hash=$decreaseHash")

                    if (decreaseHash == null) {
                        withContext(Dispatchers.Main) { postRemoveFailure(failText) }
                        return@launch
                    }

                    // 第二步必须在第一步上链之后发，否则 collect 取不到减少后的本金
                    if (!waitForReceipt(web3j, decreaseHash)) {
                        Log.e("V3Remove", "decreaseLiquidity not confirmed: $decreaseHash")
                        withContext(Dispatchers.Main) {
                            postRemoveFailure(
                                if (App.languageManager.currentLanguage == "zh") {
                                    "decreaseLiquidity 未确认，请稍后重试"
                                } else {
                                    "decreaseLiquidity not confirmed, please retry"
                                }
                            )
                        }
                        return@launch
                    }

                    nonce = nonce.add(BigInteger.ONE)
                }

                // 第二步：collect 把本金 + 手续费转回账户（uint128 最大值表示全部提取）
                val collectEncode = LiquidityV3Utils.encodeCollect(
                    item.tokenId,
                    recipient,
                    MAX_UINT128,
                    MAX_UINT128
                )
                val collectHash = TransactionContractSend.send(
                    web3j,
                    credentials,
                    positionManager,
                    collectEncode,
                    BigInteger.ZERO,
                    nonce,
                    gasPrice,
                    BigInteger("300000"),
                    chainId,
                )
                Log.i("V3Remove", "collect hash=$collectHash")

                withContext(Dispatchers.Main) {
                    if (collectHash != null) {
                        removeItem(index)
                        postRemoveSuccess(collectHash)
                    } else {
                        postRemoveFailure(failText)
                    }
                }

                // 收尾：全部移除时销毁空仓位（NFT），否则下次刷新会残留一条 0 金额仓位。
                // best-effort：失败只记日志，币已通过 collect 到账，不影响上面的结果提示
                if (collectHash != null && liquidityToRemove >= positionData.liquidity) {
                    if (waitForReceipt(web3j, collectHash)) {
                        val burnHash = TransactionContractSend.send(
                            web3j,
                            credentials,
                            positionManager,
                            LiquidityV3Utils.encodeBurn(item.tokenId),
                            BigInteger.ZERO,
                            nonce.add(BigInteger.ONE),
                            gasPrice,
                            BigInteger("200000"),
                            chainId,
                        )
                        Log.i("V3Remove", "burn hash=$burnHash")
                    } else {
                        Log.w("V3Remove", "collect not confirmed, skip burn")
                    }
                }
            } catch (e: Throwable) {
                Log.e("removeV3Liquidity", "error=$e")
                withContext(Dispatchers.Main) {
                    postRemoveFailure(e.message)
                }
            }
        }
    }

    /** uint128 最大值：collect 时作为 amount0Max / amount1Max，表示把仓位里欠的币全部提取 */
    private val MAX_UINT128: BigInteger = BigInteger.ONE.shiftLeft(128).subtract(BigInteger.ONE)

    /**
     * 等待交易打包，返回是否执行成功（receipt.status == 1）。
     *
     * V3 移除流动性是「decreaseLiquidity → collect」两笔交易，
     * 第二笔必须在第一笔上链后发送，否则取不到减少的本金；超时视为未确认。
     */
    private suspend fun waitForReceipt(
        web3j: Web3j,
        hash: String,
        timeoutMs: Long = 120_000,
        pollIntervalMs: Long = 2_000,
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val receipt = try {
                web3j.ethGetTransactionReceipt(hash).send().transactionReceipt.orElse(null)
            } catch (e: Throwable) {
                Log.e("V3Remove", "getTransactionReceipt failed: $e")
                null
            }
            if (receipt != null) {
                return receipt.isStatusOK
            }
            delay(pollIntervalMs)
        }
        return false
    }

    fun removeLiquidity(index: Int, walletA: Wallet, tokenAAddress: String, walletB: Wallet, tokenBAddress: String) {
        if (amountCaution != null) return
        if (removeSendResult is SendResult.Sending) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                withContext(Dispatchers.Main) { postRemoveSending() }
                val evmKitWrapper =
                    App.evmBlockchainManager.getEvmKitManager(walletA.token.blockchainType).evmKitWrapper
                if (evmKitWrapper == null) {
                    withContext(Dispatchers.Main) { postRemoveFailure(null) }
                    return@launch
                }
                val tokenA = Token(
                    tokenAAddress,
                    walletA.coin.name,
                    walletA.coin.code,
                    walletA.decimal
                )
                val tokenB = Token(
                    tokenBAddress,
                    walletB.coin.name,
                    walletB.coin.code,
                    walletB.decimal
                )
                val web3j = getWeb3j(selectedTab)
                val pair =
                    LiquidityPair.getPairReservesForPancakeSwap(web3j, tokenA, tokenB, getChain(selectedTab))
                if (pair == null) {
                    withContext(Dispatchers.Main) { postRemoveFailure(null) }
                    return@launch
                }
                val pairAddress = pair.get(0) as String
                // Pair returns token0/token1 already sorted; keep that order for the router call.
                val token0 = pair.get(1) as Token
                val token1 = pair.get(2) as Token

                val r0: BigInteger = pair[3] as BigInteger
                val r1: BigInteger = pair[4] as BigInteger

                // 查询 流动性代币的数量
                val poolTokenTotalSupply = TotalSupply.getTotalSupply(web3j, pairAddress)
                // 查询 当前用户拥有的流动性代币数量
                val owner = evmKitWrapper.evmKit.receiveAddress.hex
                val balanceOfAccount = BalanceOf.balanceOf(
                        web3j,
                    pairAddress,
                    owner
                )
                Log.d("Pool Token TotalSupply = {}", "$poolTokenTotalSupply")
                Log.d(
                    "BalanceOf {} = {}",
                    "$owner, ${balanceOfAccount}}"
                )

                // 计算用户在池子中的流动性占比
                val shareRate = BigDecimal(balanceOfAccount).divide(
                    BigDecimal(poolTokenTotalSupply), 18, RoundingMode.DOWN
                )
                Log.i(
                    "用户流动性占比:{}",
                    shareRate.multiply(BigDecimal("100")).toString() + "%"
                )
                val pooledR0Amount =
                    TokenAmount.toBigDecimal(token0, r0, token0.decimals).multiply(shareRate)
                val pooledR1Amount =
                    TokenAmount.toBigDecimal(token1, r1, token1.decimals).multiply(shareRate)
                Log.i("用户在池子中抵押:{} ({})", "$pooledR0Amount, ${token0.symbol}")
                Log.i("用户在池子中抵押:{} ({})", "$pooledR1Amount, ${token1.symbol}")

                // 用户期望移除抵押 的代币 的百分比;
                val removeFraction = BigDecimal(removePercent).divide(BigDecimal(100), 8, RoundingMode.DOWN)
                val removeLiquidityAmount =
                    BigDecimal(balanceOfAccount).multiply(removeFraction).toBigInteger()
                if (removeLiquidityAmount.signum() <= 0) {
                    throw IllegalArgumentException(
                        if (App.languageManager.currentLanguage == "zh") "移除数量为 0" else "Remove amount is 0"
                    )
                }
                // 将会得到的 token0 和 token1 的数量
                val removeToken0Amount = pooledR0Amount.multiply(removeFraction)
                val removeToken1Amount = pooledR1Amount.multiply(removeFraction)
                Log.i(
                    "Receive {} Amount : {}",
                    "${token0.symbol}, $removeToken0Amount"
                )
                Log.i(
                    "Receive {} Amount : {}",
                    "${token1.symbol}, $removeToken1Amount"
                )
                // 通过用户设置的滑点,计算最低移除数量.
                val removeMinToken0Amount =
                    removeToken0Amount.multiply(BigDecimal.ONE.subtract(BigDecimal(Constants.slippage)))
                val removeMinToken1Amount = removeToken1Amount.multiply(
                    BigDecimal.ONE.subtract(
                        BigDecimal(
                            Constants.slippage
                        )
                    )
                )


                // 通过合约获取流动性代币的名称 , PancakeSwap 的流动性代币名称都是 "Pancake LPs"
                val name = Name.name(web3j, pairAddress)
                val nonces = PairAddressNonce.nonce(
                        web3j,
                    pairAddress,
                    owner
                )
                val deadline = Constants.getDeadLine()
                val routerAddress = getRouter(selectedTab)
                val chainId = getChain(selectedTab).id
                val json = buildSignJson(
                    name,
                    chainId,
                    pairAddress,
                    owner,
                    routerAddress,
                    removeLiquidityAmount,
                    nonces,
                    deadline
                )
                Log.d("removeLiquidity", "permitJson=$json")

                val credentials = credentialsFromSigner(evmKitWrapper)
                if (!credentials.address.equals(owner, ignoreCase = true)) {
                    throw IllegalStateException("Signer address mismatch: ${credentials.address} vs $owner")
                }
                val structuredDataEncoder = StructuredDataEncoder(json)
                val signatureData =
                    Sign.signMessage(structuredDataEncoder.hashStructuredData(), credentials.ecKeyPair, false)
                val inputParameters: MutableList<Type<*>> = mutableListOf()
                /*
            function removeLiquidityWithPermit(
                address tokenA,
                address tokenB,
                uint liquidity,
                uint amountAMin,
                uint amountBMin,
                address to,
                uint deadline,
                bool approveMax,
                uint8 v, bytes32 r, bytes32 s
            ) external returns (uint amountA, uint amountB);
         */
                inputParameters.add(Address(token0.address))
                inputParameters.add(Address(token1.address))
                inputParameters.add(Uint256(removeLiquidityAmount))
                inputParameters.add(
                    Uint256(
                        TokenAmount.toRawBigInteger(
                            token0,
                            removeMinToken0Amount
                        )
                    )
                )
                inputParameters.add(
                    Uint256(
                        TokenAmount.toRawBigInteger(
                            token1,
                            removeMinToken1Amount
                        )
                    )
                )
                inputParameters.add(Address(evmKitWrapper.evmKit.receiveAddress.hex))
                inputParameters.add(Uint256(deadline))
                inputParameters.add(Bool(false))
                inputParameters.add(Uint8(Numeric.toBigInt(signatureData.v)))
                inputParameters.add(Bytes32(signatureData.r))
                inputParameters.add(Bytes32(signatureData.s))
                val encode = FunctionEncoder.encode(
                    MethodID.generate("removeLiquidityWithPermit(address,address,uint256,uint256,uint256,address,uint256,bool,uint8,bytes32,bytes32)"),
                    inputParameters
                )
                Log.d("removeLiquidityWithPermit encode result:{}", encode)

                // 获取 nonce
                val nonce =
                    web3j.ethGetTransactionCount(
                        evmKitWrapper.evmKit.receiveAddress.hex,
                        DefaultBlockParameterName.LATEST
                    )
                        .send().transactionCount
                val gasPrice: BigInteger = web3j.ethGasPrice()
                        .send()
                        .getGasPrice()
                // 必须传真实 chainId：默认 1 会让 SAFE4/BSC 签名恢复出错误 sender → invalid sender
                val hash = TransactionContractSend.send(
                    web3j,
                    credentials,
                    routerAddress,
                    encode,
                    BigInteger.ZERO,
                    nonce,
                    gasPrice,
                    BigInteger("500000"),
                    chainId.toLong(),
                )
                // 0xab43576d55e54c3c51ecff56b030cd83945ec7ee0892539953a8ee467570a73d
                // 0xab43576d55e54c3c51ecff56b030cd83945ec7ee0892539953a8ee467570a73d
                Log.i("Execute Router.removeLiquidityWithPermit Hash ", "= $hash")
                withContext(Dispatchers.Main) {
                    if (hash != null) {
                        removeItem(index)
                        postRemoveSuccess(hash)
                    } else {
                        postRemoveFailure(null)
                    }
                }
             //   refresh()
            } catch (e: Throwable) {
                Log.e("removeLiquidity", "error=$e")
                withContext(Dispatchers.Main) {
                    postRemoveFailure(e.message)
                }
            }
        }
    }


    /**
     * web3j Credentials 需要 64 位 hex 私钥；[BigInteger.toString](16) 会丢掉前导 0，
     * 短私钥在部分账户上会恢复成错误地址。
     */
    private fun credentialsFromSigner(evmKitWrapper: EvmKitWrapper): Credentials {
        val keyHex = evmKitWrapper.signer!!.privateKey.toString(16).padStart(64, '0')
        return Credentials.create(keyHex)
    }

    private fun buildSignJson(
        name: String,
        chainId: Int,
        pairAddress: String,
        owner: String,
        spender: String,
        value: BigInteger,
        nonce: BigInteger,
        deadline: BigInteger
    ): String {
        // Build EIP-712 JSON from Maps. PermitData's private Types nested class can
        // serialize to a null/empty `types` under Gson+R8, and StructuredDataEncoder
        // then NPEs on HashMap.keySet().
        fun field(n: String, t: String) = mapOf("name" to n, "type" to t)
        val payload = mapOf(
            "types" to mapOf(
                "EIP712Domain" to listOf(
                    field("name", "string"),
                    field("version", "string"),
                    field("chainId", "uint256"),
                    field("verifyingContract", "address"),
                ),
                "Permit" to listOf(
                    field("owner", "address"),
                    field("spender", "address"),
                    field("value", "uint256"),
                    field("nonce", "uint256"),
                    field("deadline", "uint256"),
                ),
            ),
            "primaryType" to "Permit",
            "domain" to mapOf(
                "name" to name,
                "version" to "1",
                "chainId" to chainId,
                "verifyingContract" to pairAddress,
            ),
            "message" to mapOf(
                "owner" to owner,
                "spender" to spender,
                // Decimal strings avoid JSON number precision loss on LP amounts (>= 2^53).
                "value" to value.toString(10),
                "nonce" to nonce.toString(10),
                "deadline" to deadline.toString(10),
            ),
        )
        return Gson().toJson(payload)
    }

    override fun onCleared() {
        disposable.dispose()
    }
}

data class LiquidityUiState(
    val liquidityViewItems: List<LiquidityViewItem>,
    val viewState: ViewState,
    val isRefreshing: Boolean,
    val selectPercent: Int,
    val amountCaution: HSCaution? = null,
    val queryFailed: Boolean = false
)


/*private class PermitData {
    var types = Types()
    var primaryType = "Permit"
    var domain = Domain()
    var message = Message()

    class Domain {
        var name: String? = null
        var version: String? = null
        var chainId: Int? = null
        var verifyingContract: String? = null
    }

    class Message {
        var owner: String? = null
        var spender: String? = null
        var value: BigInteger? = null
        var nonce: String? = null
        var deadline: Long = 0
    }

    class Types {
        var eIP712Domain = arrayOf(
            TypeDefine("name", "string"),
            TypeDefine("version", "string"),
            TypeDefine("chainId", "uint256"),
            TypeDefine("verifyingContract", "address")
        )
        var permit = arrayOf(
            TypeDefine("owner", "address"),
            TypeDefine("spender", "address"),
            TypeDefine("value", "uint256"),
            TypeDefine("nonce", "uint256"),
            TypeDefine("deadline", "uint256")
        )
    }

    class TypeDefine(var name: String, var type: String)
}*/
