package io.horizontalsystems.bankwallet.modules.send.evm

import android.os.Parcelable
import io.horizontalsystems.ethereumkit.models.TransactionData
import io.horizontalsystems.walletkit.core.Warning
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable
import java.math.BigDecimal

data class SendEvmData(
    val transactionData: TransactionData,
    val additionalInfo: AdditionalInfo? = null,
    val warnings: List<Warning> = listOf(),
) {
    sealed class AdditionalInfo : Parcelable {
        @Parcelize
        @Serializable
        class Send(val info: SendInfo) : AdditionalInfo()

        @Parcelize
        class Uniswap(val info: UniswapInfo) : AdditionalInfo()

        @Parcelize
        class Liquidity(val info: UniswapLiquidityInfo) : AdditionalInfo()

        @Parcelize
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

        @Parcelize
        class OneInchSwap(val info: OneInchSwapInfo) : AdditionalInfo()

        val oneInchSwapInfo: OneInchSwapInfo?
            get() = (this as? OneInchSwap)?.info
    }

    @Parcelize
    @Serializable
    data class SendInfo(
        val nftShortMeta: NftShortMeta? = null,
        val domain: String? = null,
    ) : Parcelable

    @Parcelize
    @Serializable
    data class NftShortMeta(
        val nftName: String,
        val previewImageUrl: String?,
    ) : Parcelable

    @Parcelize
    data class DappInfo(
        val dAppName: String?,
    ) : Parcelable

    @Parcelize
    data class UniswapInfo(
        val estimatedOut: BigDecimal,
        val estimatedIn: BigDecimal,
        val slippage: String? = null,
        val deadline: String? = null,
        val recipientDomain: String? = null,
        val price: String? = null,
        val priceImpact: EvmPriceImpactViewItem? = null,
        val gasPrice: String? = null,
    ) : Parcelable

    @Parcelize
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
    ) : Parcelable

    @Parcelize
    data class OneInchSwapInfo(
        val coinFrom: io.horizontalsystems.marketkit.models.Token,
        val coinTo: io.horizontalsystems.marketkit.models.Token,
        val amountFrom: BigDecimal,
        val estimatedAmountTo: BigDecimal,
        val slippage: BigDecimal,
        val recipient: io.horizontalsystems.bankwallet.entities.Address?,
    ) : Parcelable
}

enum class EvmPriceImpactLevel {
    Normal, Warning, Forbidden, Negligible
}

@Parcelize
data class EvmPriceImpactViewItem(
    val level: EvmPriceImpactLevel,
    val value: String,
) : Parcelable
