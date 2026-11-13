package io.horizontalsystems.bankwallet.modules.swap.liquidity
import io.horizontalsystems.walletkit.core.getEvmKitManager

import android.os.Bundle
import android.os.Parcelable
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.Warning
import io.horizontalsystems.bankwallet.core.fiat.AmountTypeSwitchServiceSendEvm
import io.horizontalsystems.bankwallet.core.fiat.FiatService
import io.horizontalsystems.bankwallet.entities.Address
import io.horizontalsystems.walletkit.entities.CurrencyValue
import io.horizontalsystems.walletkit.modules.multiswap.TimerService
import io.horizontalsystems.bankwallet.modules.swap.*
import io.horizontalsystems.bankwallet.modules.swap.liquidity.allowance.LiquidityAllowanceService
import io.horizontalsystems.bankwallet.modules.swap.liquidity.allowance.LiquidityAllowanceViewModel
import io.horizontalsystems.bankwallet.modules.swap.liquidity.allowance.LiquidityPendingAllowanceService
import io.horizontalsystems.walletkit.ui.compose.Select
import io.horizontalsystems.walletkit.ui.compose.TranslatableString
import io.horizontalsystems.walletkit.ui.compose.WithTranslatableTitle
import io.horizontalsystems.ethereumkit.core.EthereumKit
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Token
import kotlinx.coroutines.flow.Flow
import kotlinx.parcelize.Parcelize
import java.math.BigDecimal
import java.math.BigInteger
import java.util.*
import kotlin.math.absoluteValue

object LiquidityMainModule {

    private const val tokenFromKey = "token_from_key"
    const val resultKey = "liquidity_settings_result"
    const val swapSettingsRecipientKey = "liquidity_settings_recipient"
    const val swapSettingsSlippageKey = "liquidity_settings_slippage"
    const val swapSettingsTtlKey = "liquidity_settings_ttl"

    fun prepareParams(tokenFrom: Token) = bundleOf(tokenFromKey to tokenFrom)

    data class ProviderViewItem(
        val provider: SwapMainModule.ISwapProvider,
        val selected: Boolean,
    )

    class Factory(arguments: Bundle) : ViewModelProvider.Factory {
        private val input: Bundle? = arguments.getParcelable("input")
        private val tokenFrom: Token? = input?.getParcelable(tokenFromKey)
        private val swapProviders: List<SwapMainModule.ISwapProvider> = listOf(
            PancakeLiquidityProvider,
            PancakeV3LiquidityProvider,
            UniswapLiquidityProvider,
            UniswapV3LiquidityProvider,
            Safe4LiquidityProvider
        )
        private val switchService by lazy { AmountTypeSwitchServiceSendEvm() }
        private val swapMainXService by lazy { LiquidityMainService(tokenFrom, swapProviders, App.localStorage) }
        private val evmKitWrapper by lazy { App.evmBlockchainManager.getEvmKitManager(swapMainXService.dex.blockchainType).evmKitWrapper }
        private val evmKit: EthereumKit = evmKitWrapper?.evmKit ?: throw Exception("EvmKit is not initialized")
        private val allowanceServiceA by lazy { LiquidityAllowanceService(App.adapterManager, evmKit) }
        private val allowanceServiceB by lazy { LiquidityAllowanceService(App.adapterManager, evmKit) }
        private val pendingAllowanceServiceA by lazy { LiquidityPendingAllowanceService(App.adapterManager, allowanceServiceA) }
        private val pendingAllowanceServiceB by lazy { LiquidityPendingAllowanceService(App.adapterManager, allowanceServiceB) }
        private val errorShareService by lazy { ErrorShareService() }

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {

            return when (modelClass) {
                LiquidityMainViewModel::class.java -> {
                    val fromFiatService =
                        FiatService(switchService, App.currencyManager, App.marketKit)
//                    switchService.fromListener = fromFiatService
                    val toFiatService = FiatService(switchService, App.currencyManager, App.marketKit)
//                    switchService.toListener = toFiatService

                    val fromTokenService = LiquidityTokenService(
                        switchService = switchService,
                        fiatService = fromFiatService,
                        resetAmountOnCoinSelect = true,
                        initialToken = tokenFrom
                    )
                    val toTokenService = LiquidityTokenService(
                        switchService = switchService,
                        fiatService = toFiatService,
                        resetAmountOnCoinSelect = false,
                        initialToken = null
                    )

                    val formatter = LiquidityViewItemHelper(App.numberFormatter)
                    LiquidityMainViewModel(
                        formatter,
                        swapMainXService,
                        switchService,
                        fromTokenService,
                        toTokenService,
                        allowanceServiceA,
                        allowanceServiceB,
                        pendingAllowanceServiceA,
                        pendingAllowanceServiceB,
                        errorShareService,
                        TimerService(),
                        App.currencyManager,
                        App.adapterManager,
                        evmKitWrapper
                    ) as T
                }

                LiquidityAllowanceViewModel::class.java -> {
                    LiquidityAllowanceViewModel(
                        errorShareService,
                        allowanceServiceA,
                        allowanceServiceB,
                        pendingAllowanceServiceA,
                        pendingAllowanceServiceB,
                        SwapViewItemHelper(App.numberFormatter)
                    ) as T
                }

                else -> throw IllegalArgumentException()
            }
        }

    }

    interface ISwapTradeService {
        val state: SwapResultState
        val stateFlow: Flow<SwapResultState>
        val recipient: Address?
        val slippage: BigDecimal
        val ttl: Long? get() = null

        fun stop()
        fun fetchSwapData(
            tokenFrom: Token?,
            tokenTo: Token?,
            amountFrom: BigDecimal?,
            amountTo: BigDecimal?,
            exactType: SwapMainModule.ExactType
        )

        fun updateSwapSettings(recipient: Address?, slippage: BigDecimal?, ttl: Long?)
    }

    data class SwapState(
        val dex: SwapMainModule.Dex,
        val providerViewItems: List<ProviderViewItem>,
        val availableBalance: String?,
        val availableBalanceB: String?,
        val amountTypeSelect: Select<AmountTypeItem>,
        val amountTypeSelectEnabled: Boolean,
        val fromState: SwapCoinCardViewState,
        val toState: SwapCoinCardViewState,
        val tradeView: TradeViewX?,
        val tradePriceExpiration: Float?,
        val error: String?,
        val buttons: SwapMainModule.SwapButtons2,
        val hasNonZeroBalance: Boolean?,
        val recipient: Address?,
        val slippage: BigDecimal,
        val ttl: Long?,
        val refocusKey: Long
    )

    data class SwapCoinCardViewState(
        val token: Token?,
        val uuid: Long,
        val inputState: SwapAmountInputState,
    )

    data class SwapAmountInputState(
        val amount: String,
        val secondaryInfo: String,
        val primaryPrefix: String?,
        val validDecimals: Int,
        val amountEnabled: Boolean,
        val dimAmount: Boolean,
    )

    @Parcelize
    data class PriceImpactViewItem(val level: PriceImpactLevel, val value: String) : Parcelable

    sealed class AmountTypeItem : WithTranslatableTitle {
        object Coin : AmountTypeItem()
        class Currency(val name: String) : AmountTypeItem()

        override val title: TranslatableString
            get() = when (this) {
                Coin -> TranslatableString.ResString(R.string.Swap_AmountTypeCoin)
                is Currency -> TranslatableString.PlainString(name)
            }

        override fun equals(other: Any?): Boolean {
            return other is Coin && this is Coin || other is Currency && this is Currency && other.name == this.name
        }

        override fun hashCode() = when (this) {
            Coin -> javaClass.hashCode()
            is Currency -> name.hashCode()
        }
    }

    sealed class SwapResultState {
        object Loading : SwapResultState()
        class Ready(val swapData: SwapData) : SwapResultState()
        class NotReady(val errors: List<Throwable> = listOf()) : SwapResultState()
    }

    sealed class SwapData {
        data class OneInchData(val data: OneInchSwapParameters) : SwapData()
        data class UniswapData(val data: UniversalSwapTradeData) : SwapData() {
            private val normalPriceImpact = BigDecimal(1)
            private val warningPriceImpact = BigDecimal(5)
            private val forbiddenPriceImpact = BigDecimal(20)

            val priceImpactLevel: PriceImpactLevel? = data.priceImpact?.let {
                when {
                    it >= BigDecimal.ZERO && it < normalPriceImpact -> PriceImpactLevel.Negligible
                    it >= normalPriceImpact && it < warningPriceImpact -> PriceImpactLevel.Normal
                    it >= warningPriceImpact && it < forbiddenPriceImpact -> PriceImpactLevel.Warning
                    else -> PriceImpactLevel.Forbidden
                }
            }
        }
    }

    data class TradeViewX(
        val providerTradeData: ProviderTradeData,
        val expired: Boolean = false
    )

    sealed class ProviderTradeData {
        class OneInchTradeViewItem(
            val primaryPrice: String? = null,
            val secondaryPrice: String? = null,
        ) : ProviderTradeData()

        class UniswapTradeViewItem(
            val primaryPrice: String? = null,
            val secondaryPrice: String? = null,
            val priceImpact: PriceImpactViewItem? = null,
        ) : ProviderTradeData()
    }

    /*@Parcelize
    class Dex(val blockchain: Blockchain, val provider: ILiquidityProvider) : Parcelable {
        val blockchainType get() = blockchain.type
    }*/

    /*interface ILiquidityProvider : Parcelable {
        val id: String
        val title: String
        val url: String
        val supportsExactOut: Boolean

        fun supports(blockchainType: BlockchainType): Boolean
    }*/

    @Parcelize
    object PancakeLiquidityProvider : SwapMainModule.ISwapProvider {
        override val id get() = "pancake_liquidity"
        override val title get() = "PancakeSwap"
        override val url get() = "https://pancakeswap.finance/"
        override val supportsExactOut get() = true

        override fun supports(blockchainType: BlockchainType) = when (blockchainType) {
            BlockchainType.BinanceSmartChain -> true
            else -> false
        }
    }

    @Parcelize
    object PancakeV3LiquidityProvider : SwapMainModule.ISwapProvider {
        override val id get() = "pancake_v3_liquidity"
        override val title get() = "PancakeSwap V3"
        override val url get() = "https://pancakeswap.finance/"
        override val supportsExactOut get() = true

        override fun supports(blockchainType: BlockchainType) = when (blockchainType) {
            BlockchainType.BinanceSmartChain -> true
            else -> false
        }
    }

    @Parcelize
    object UniswapLiquidityProvider : SwapMainModule.ISwapProvider {
        override val id get() = "uniswap_liquidity"
        override val title get() = "Uniswap V2"
        override val url get() = "https://uniswap.org/"
        override val supportsExactOut get() = true

        override fun supports(blockchainType: BlockchainType) = when (blockchainType) {
            BlockchainType.Ethereum -> true
            else -> false
        }
    }

    @Parcelize
    object UniswapV3LiquidityProvider : SwapMainModule.ISwapProvider {
        override val id get() = "uniswap_v3_liquidity"
        override val title get() = "Uniswap V3"
        override val url get() = "https://uniswap.org/"
        override val supportsExactOut get() = true

        override fun supports(blockchainType: BlockchainType) = when (blockchainType) {
            BlockchainType.Ethereum -> true
            else -> false
        }
    }

    @Parcelize
    object Safe4LiquidityProvider : SwapMainModule.ISwapProvider {
        override val id get() = "safe4_liquidity"
        override val title get() = "SafeSwap"
        override val url get() = "https://safecoreswap.com/"
        override val supportsExactOut get() = true

        override fun supports(blockchainType: BlockchainType) = when (blockchainType) {
            BlockchainType.SafeFour -> true
            else -> false
        }
    }

/*    @Parcelize
    data class ApproveData(
        val dex: SwapMainModule.Dex,
        val token: Token,
        val spenderAddress: String,
        val amount: BigDecimal,
        val allowance: BigDecimal
    ) : Parcelable*/

    @Parcelize
    enum class PriceImpactLevel : Parcelable {
        Negligible, Normal, Warning, Forbidden
    }

    abstract class UniswapWarnings : Warning() {
        object PriceImpactWarning : UniswapWarnings()
        class PriceImpactForbidden(val providerName: String) : UniswapWarnings()
    }

    @Parcelize
    data class OneInchSwapParameters(
        val tokenFrom: Token,
        val tokenTo: Token,
        val amountFrom: BigDecimal,
        val amountTo: BigDecimal,
        val slippage: BigDecimal,
        val recipient: Address? = null
    ) : Parcelable

    sealed class SwapError : Throwable() {
        object InsufficientBalanceFrom : SwapError()
        object InsufficientAllowance : SwapError()
        object RevokeAllowanceRequired : SwapError()
        object ForbiddenPriceImpactLevel : SwapError()
    }

    /*@Parcelize
    data class CoinBalanceItem(
        val token: Token,
        val balance: BigDecimal?,
        val fiatBalanceValue: CurrencyValue?,
    ) : Parcelable
*/
}

fun BigDecimal.scaleUp(scale: Int): BigInteger {
    val exponent = scale - scale()

    return if (exponent >= 0) {
        unscaledValue() * BigInteger.TEN.pow(exponent)
    } else {
        unscaledValue() / BigInteger.TEN.pow(exponent.absoluteValue)
    }
}
