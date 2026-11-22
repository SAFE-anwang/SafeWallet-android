package io.horizontalsystems.bankwallet.modules.send.evm

import io.horizontalsystems.ethereumkit.models.TransactionData
import io.horizontalsystems.walletkit.core.Warning
import kotlinx.serialization.Serializable
import java.math.BigDecimal

data class SendEvmData(
    val transactionData: TransactionData,
    val additionalInfo: AdditionalInfo? = null,
    val warnings: List<Warning> = listOf(),
) {
    sealed class AdditionalInfo {
        @Serializable
        class Send(val info: SendInfo) : AdditionalInfo()

        class Uniswap(val info: UniswapInfo) : AdditionalInfo()

        class Liquidity(val info: UniswapLiquidityInfo) : AdditionalInfo()

        class DAppInfo(val info: DappInfo) : AdditionalInfo()

        val sendInfo: SendInfo?
            get() = (this as? Send)?.info

        val uniswapInfo: UniswapInfo?
            get() = (this as? Uniswap)?.info

        val liquidityInfo: UniswapLiquidityInfo?
            get() = (this as? Liquidity)?.info

        val dAppInfo: DappInfo?
            get() = (this as? DAppInfo)?.info

        val walletConnectInfo: DappInfo?
            get() = dAppInfo

        class OneInchSwap(val info: OneInchSwapInfo) : AdditionalInfo()

        val oneInchSwapInfo: OneInchSwapInfo?
            get() = (this as? OneInchSwap)?.info
    }

    @Serializable
    data class SendInfo(
        val nftShortMeta: NftShortMeta? = null,
        val domain: String? = null,
    )

    @Serializable
    data class NftShortMeta(
        val nftName: String,
        val previewImageUrl: String?,
    )

    data class DappInfo(
        val dAppName: String?,
    )

    data class UniswapInfo(
        val estimatedOut: BigDecimal,
        val estimatedIn: BigDecimal,
        val slippage: String? = null,
        val deadline: String? = null,
        val recipientDomain: String? = null,
        val price: String? = null,
        val priceImpact: EvmPriceImpactViewItem? = null,
        val gasPrice: String? = null,
    )

    data class UniswapLiquidityInfo(
        val estimatedOut: BigDecimal,
        val estimatedIn: BigDecimal,
        val slippage: String? = null,
        val deadline: String? = null,
        val recipientDomain: String? = null,
        val price: String? = null,
        val priceImpact: EvmPriceImpactViewItem? = null,
        val gasPrice: String? = null,
        val isCreatePoll: Boolean = false,
    )

    data class OneInchSwapInfo(
        val coinFrom: io.horizontalsystems.marketkit.models.Token,
        val coinTo: io.horizontalsystems.marketkit.models.Token,
        val amountFrom: BigDecimal,
        val estimatedAmountTo: BigDecimal,
        val slippage: BigDecimal,
        val recipient: io.horizontalsystems.bankwallet.entities.Address?,
    )
}

enum class EvmPriceImpactLevel {
    Normal, Warning, Forbidden, Negligible
}

data class EvmPriceImpactViewItem(
    val level: EvmPriceImpactLevel,
    val value: String,
)
