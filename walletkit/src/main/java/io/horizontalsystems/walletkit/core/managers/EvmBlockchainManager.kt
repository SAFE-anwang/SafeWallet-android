package io.horizontalsystems.walletkit.core.managers

import io.horizontalsystems.walletkit.core.BackgroundManager
import io.horizontalsystems.walletkit.core.factories.EvmAccountManagerFactory
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.marketkit.models.TokenQuery
import io.horizontalsystems.marketkit.models.TokenType

class EvmBlockchainManager(
    private val marketKit: MarketKitWrapper,
) {

    val allBlockchains: List<Blockchain>
        get() = marketKit.blockchains(blockchainTypes.map { it.uid })

    val allMainNetBlockchains: List<Blockchain>
        get() = marketKit.blockchains(blockchainTypes.map { it.uid })

    fun getChain(blockchainType: BlockchainType) = when (blockchainType) {
        BlockchainType.Ethereum -> Chain.Ethereum
        BlockchainType.BinanceSmartChain -> Chain.BinanceSmartChain
        BlockchainType.Polygon -> Chain.Polygon
        BlockchainType.Avalanche -> Chain.Avalanche
        BlockchainType.Optimism -> Chain.Optimism
        BlockchainType.Base -> Chain.Base
        BlockchainType.ZkSync -> Chain.ZkSync
        BlockchainType.ArbitrumOne -> Chain.ArbitrumOne
        BlockchainType.Gnosis -> Chain.Gnosis
        BlockchainType.Fantom -> Chain.Fantom
        BlockchainType.SafeFour -> if (Chain.isSafe4TestMode) Chain.SafeFourTestNet else Chain.SafeFour
        else -> throw IllegalArgumentException("Unsupported blockchain type $blockchainType")
    }

    /** EVM chain ids without depending on the kit's Chain enum. */
    fun getChainId(blockchainType: BlockchainType): Int? = when (blockchainType) {
        BlockchainType.Ethereum -> 1
        BlockchainType.BinanceSmartChain -> 56
        BlockchainType.Polygon -> 137
        BlockchainType.Avalanche -> 43114
        BlockchainType.Optimism -> 10
        BlockchainType.Base -> 8453
        BlockchainType.ZkSync -> 324
        BlockchainType.RobinhoodChain -> 4663
        BlockchainType.Arc -> 5042
        BlockchainType.ArbitrumOne -> 42161
        BlockchainType.Gnosis -> 100
        BlockchainType.Fantom -> 250
        else -> null
    }

    fun resyncSafeFour() {
        val blockchainType = BlockchainType.SafeFour
        App.adapterManager.clearAdaptersForBlockchain(blockchainType)
    }

    fun getBlockchain(chainId: Int): Blockchain? =
        allBlockchains.firstOrNull { getChainId(it.type) == chainId }

    fun getBlockchain(token: Token): Blockchain? =
        allBlockchains.firstOrNull { token.blockchain == it }

    fun getBlockchain(blockchainType: BlockchainType): Blockchain? =
        allBlockchains.firstOrNull { it.type == blockchainType }

    fun getBaseToken(blockchainType: BlockchainType): Token? =
        marketKit.token(TokenQuery(blockchainType, TokenType.Native))

    fun getBaseToken(blockchainType: BlockchainType, address: String): Token? =
        marketKit.token(TokenQuery(blockchainType, TokenType.Eip20(address)))

    companion object{
        val blockchainTypes = listOf(
            BlockchainType.SafeFour,
            BlockchainType.Ethereum,
            BlockchainType.BinanceSmartChain,
            BlockchainType.Polygon,
            BlockchainType.Avalanche,
            BlockchainType.Optimism,
            BlockchainType.ArbitrumOne,
            BlockchainType.Gnosis,
            BlockchainType.Fantom,
            BlockchainType.Base,
            BlockchainType.ZkSync,
            BlockchainType.RobinhoodChain,
            BlockchainType.Arc,
        )
    }
}
