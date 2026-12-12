package io.horizontalsystems.walletkit.core.managers

import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.ethereumkit.models.RpcSource
import io.horizontalsystems.ethereumkit.models.TransactionSource
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.providers.IAppConfigProvider
import io.horizontalsystems.walletkit.entities.EvmSyncSource
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean

// Maps the kit-free sync-source entity to ethereum-kit types at the kit boundary.
val EvmSyncSource.rpcSource: RpcSource
    get() = if (isWebSocket) {
        RpcSource.WebSocket(uri, auth)
    } else {
        RpcSource.Http(uris, auth)
    }

/**
 * Process-wide Etherscan vs Chainstack preference. App persists MMKV and sets this on boot/save.
 * Default true = paid Chainstack (matches RPC defaults for BSC/Polygon/Arb/Op/Avax/Fantom/ETH).
 */
object EvmTransactionSourcePreference {
    private val chainstack = AtomicBoolean(true)

    var useChainstack: Boolean
        get() = chainstack.get()
        set(value) { chainstack.set(value) }
}

fun evmTransactionSource(blockchainType: BlockchainType, appConfigProvider: IAppConfigProvider): TransactionSource =
    when (blockchainType) {
        // Etherscan V2 requires Etherscan API keys for all chains (legacy bscscan keys are rejected).
        BlockchainType.Ethereum -> TransactionSource.ethereum(appConfigProvider.etherscanApiKey)
        BlockchainType.BinanceSmartChain -> TransactionSource.binance(appConfigProvider.bscscanApiKey)
        BlockchainType.Avalanche -> TransactionSource.avalanche(appConfigProvider.bscscanApiKey)
        BlockchainType.Optimism -> TransactionSource.optimism(appConfigProvider.bscscanApiKey)
        BlockchainType.Base -> TransactionSource.base(appConfigProvider.bscscanApiKey)
        BlockchainType.Polygon -> TransactionSource.polygon(appConfigProvider.etherscanApiKey)
        BlockchainType.ArbitrumOne -> TransactionSource.arbitrumOne(appConfigProvider.etherscanApiKey)
        BlockchainType.Gnosis -> TransactionSource.gnosis(appConfigProvider.etherscanApiKey)
        BlockchainType.Fantom -> TransactionSource.fantom(appConfigProvider.etherscanApiKey)
        BlockchainType.ZkSync -> TransactionSource.zkSync(appConfigProvider.blockscoutApiKey)
        // Etherscan V2 serves both via chainid (Robinhood=4663, Arc=5042).
        BlockchainType.RobinhoodChain -> TransactionSource.robinhoodChain(appConfigProvider.etherscanApiKey)
        BlockchainType.Arc -> TransactionSource.arc(appConfigProvider.etherscanApiKey)
        BlockchainType.SafeFour -> {
            val isTestNet = App.localStorage.isSafe4TestNet
            Chain.isSafe4TestMode = isTestNet
            TransactionSource.safeFourscan(appConfigProvider.bscscanApiKey.firstOrNull() ?: "")
        }
        else -> throw IllegalArgumentException("No transaction source for ${blockchainType.uid}")
    }

/**
 * Resolve history sync source from the global Etherscan / Chainstack preference.
 */
fun resolveEvmTransactionSource(
    blockchainType: BlockchainType,
    appConfigProvider: IAppConfigProvider = App.appConfigProvider,
): TransactionSource {
    if (EvmTransactionSourcePreference.useChainstack) {
        chainstackTransactionSource(blockchainType, appConfigProvider)?.let { return it }
    }
    return evmTransactionSource(blockchainType, appConfigProvider)
}

fun chainstackTransactionSource(
    blockchainType: BlockchainType,
    appConfigProvider: IAppConfigProvider = App.appConfigProvider,
): TransactionSource? {
    val rpcSource = chainstackRpcSource(blockchainType, appConfigProvider) ?: return null
    val txBaseUrl = when (blockchainType) {
        BlockchainType.Ethereum -> "https://etherscan.io"
        BlockchainType.BinanceSmartChain -> "https://bscscan.com"
        BlockchainType.Polygon -> "https://polygonscan.com"
        BlockchainType.Avalanche -> "https://snowtrace.io"
        BlockchainType.Optimism -> "https://optimistic.etherscan.io"
        BlockchainType.Base -> "https://basescan.org"
        BlockchainType.ArbitrumOne -> "https://arbiscan.io"
        BlockchainType.Gnosis -> "https://gnosisscan.io"
        BlockchainType.Fantom -> "https://ftmscan.com"
        BlockchainType.ZkSync -> "https://era.zksync.network"
        BlockchainType.RobinhoodChain -> "https://robin.etherscan.io"
        BlockchainType.Arc -> "https://arc.etherscan.io"
        else -> return null
    }
    return TransactionSource.chainstack(rpcSource.uris.map { it.toString() }, txBaseUrl)
}

fun chainstackRpcSource(
    blockchainType: BlockchainType,
    appConfigProvider: IAppConfigProvider = App.appConfigProvider,
): RpcSource.Http? {
    return when (blockchainType) {
        BlockchainType.Ethereum -> RpcSource.Http(
            listOf(URI(appConfigProvider.blocksDecodedEthereumRpc)),
            null
        )
        BlockchainType.BinanceSmartChain -> RpcSource.bscRpcHttp()
        BlockchainType.Polygon -> RpcSource.polygonRpcHttp()
        BlockchainType.Avalanche -> RpcSource.avaxNetworkHttp()
        BlockchainType.Optimism -> RpcSource.optimismRpcHttp()
        BlockchainType.ArbitrumOne -> RpcSource.arbitrumOneRpcHttp()
        BlockchainType.Gnosis -> RpcSource.gnosisRpcHttp()
        BlockchainType.Fantom -> RpcSource.fantomRpcHttp()
        BlockchainType.Base -> RpcSource.baseRpcHttp()
        BlockchainType.ZkSync -> RpcSource.zkSyncRpcHttp()
        BlockchainType.RobinhoodChain -> RpcSource.Http(
            listOf(URI("https://rpc.mainnet.chain.robinhood.com")),
            null
        )
        BlockchainType.Arc -> RpcSource.Http(
            listOf(
                URI("https://arc-rpc.publicnode.com"),
                URI("https://arc.drpc.org"),
            ),
            null
        )
        else -> null
    }
}