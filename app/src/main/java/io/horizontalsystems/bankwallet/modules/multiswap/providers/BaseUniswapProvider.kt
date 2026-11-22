package io.horizontalsystems.bankwallet.modules.multiswap.providers

import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.modules.multiswap.providers.RiskLevel

abstract class BaseUniswapProvider {
    abstract val id: String
    abstract val title: String
    abstract val riskLevel: RiskLevel

    open fun supports(blockchainType: BlockchainType): Boolean = false
}
