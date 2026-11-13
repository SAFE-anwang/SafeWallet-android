package io.horizontalsystems.bankwallet.modules.multiswap.providers

import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.modules.multiswap.providers.RiskLevel

object SafeSwapProvider : BaseUniswapProvider() {
    // TODO::
    override val id = "safe"
    override val title = "SafeSwap"
    override val riskLevel: RiskLevel
        get() = RiskLevel.EXCELLENT

    //    override val url = "https://safecoreswap.com/"
//    override val icon = R.drawable.ic_safe_20

    override fun supports(blockchainType: BlockchainType): Boolean {
        return blockchainType == BlockchainType.Ethereum || blockchainType == BlockchainType.BinanceSmartChain || blockchainType == BlockchainType.SafeFour
    }
}
