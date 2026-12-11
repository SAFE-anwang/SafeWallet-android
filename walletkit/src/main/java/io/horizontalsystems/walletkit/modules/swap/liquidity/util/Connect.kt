package io.horizontalsystems.walletkit.modules.swap.liquidity.util

import android.util.Log
import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.ethereumkit.network.TrustAllSsl
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.core.App
import org.web3j.protocol.Web3j
import org.web3j.protocol.http.HttpService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Web3j RPC connector for liquidity queries.
 *
 * Uses multiple HTTP endpoints per chain and rotates on failure so transient
 * network / provider outages (BSC / ETH / SAFE) do not empty the list.
 */
object Connect {
    private const val TAG = "LiquidityConnect"

    private val BSC_ENDPOINTS = listOf(
        "https://bsc-dataseed.binance.org/",
        "https://bsc-dataseed1.binance.org/",
        "https://bsc-dataseed2.binance.org/",
        "https://bsc-dataseed1.defibit.io/",
        "https://bsc-dataseed1.ninicoin.io/",
        "https://bsc-rpc.publicnode.com",
        "https://bscrpc.com",
    )

    private val ETH_FALLBACK_ENDPOINTS = listOf(
        "https://eth.llamarpc.com",
        "https://ethereum-rpc.publicnode.com",
        "https://cloudflare-eth.com",
        "https://rpc.ankr.com/eth",
    )

    private val SAFE4_ENDPOINTS = listOf(
        "https://safe4.anwang.com/rpc",
    )

    private val SAFE4_TESTNET_ENDPOINTS = listOf(
        "https://safe4testnet.anwang.com/rpc",
    )

    private val endpointIndex = mapOf(
        Chain.BinanceSmartChain to AtomicInteger(0),
        Chain.Ethereum to AtomicInteger(0),
        Chain.SafeFour to AtomicInteger(0),
        Chain.SafeFourTestNet to AtomicInteger(0),
    )

    @JvmStatic
    fun connect(chain: Chain): Web3j {
        val urls = endpoints(chain)
        val index = endpointIndex[chain]?.get()?.rem(urls.size) ?: 0
        return build(chain, urls[index])
    }

    /** Rebuild client on the next RPC URL for [chain] (call after network failure). */
    @JvmStatic
    fun reconnect(chain: Chain): Web3j {
        val urls = endpoints(chain)
        val next = endpointIndex[chain]?.incrementAndGet()?.rem(urls.size) ?: 0
        Log.w(TAG, "reconnect ${chain} -> ${urls[next]}")
        return build(chain, urls[next])
    }

    fun endpoints(chain: Chain): List<String> {
        val hardcoded = when (chain) {
            Chain.Ethereum -> ethEndpoints()
            Chain.BinanceSmartChain -> BSC_ENDPOINTS
            Chain.SafeFour -> SAFE4_ENDPOINTS
            Chain.SafeFourTestNet -> SAFE4_TESTNET_ENDPOINTS
            else -> error("Unsupported chain for Connect: $chain")
        }
        val fromSettings = syncSourceUrls(chain)
        // Prefer user/current sync source first, then public fallbacks.
        return (fromSettings + hardcoded).distinct()
    }

    private fun ethEndpoints(): List<String> {
        val primary = buildList {
            try {
                val rpc = App.appConfigProvider.blocksDecodedEthereumRpc
                if (rpc.isNotBlank()) add(rpc)
            } catch (_: Exception) {
            }
            try {
                val infuraId = App.appConfigProvider.infuraProjectId
                if (infuraId.isNotBlank()) {
                    add("https://mainnet.infura.io/v3/$infuraId")
                }
            } catch (_: Exception) {
            }
        }
        return primary + ETH_FALLBACK_ENDPOINTS
    }

    private fun syncSourceUrls(chain: Chain): List<String> {
        val blockchainType = when (chain) {
            Chain.Ethereum -> BlockchainType.Ethereum
            Chain.BinanceSmartChain -> BlockchainType.BinanceSmartChain
            Chain.SafeFour, Chain.SafeFourTestNet -> BlockchainType.SafeFour
            else -> return emptyList()
        }
        return try {
            val current = App.evmSyncSourceManager.getHttpSyncSource(blockchainType)
            val all = App.evmSyncSourceManager.allSyncSources(blockchainType)
                .filter { it.isHttp }
            val ordered = listOfNotNull(current) + all.filter { it != current }
            ordered.flatMap { source -> source.uris.map { it.toString() } }
                .filter { it.startsWith("http", ignoreCase = true) }
        } catch (e: Exception) {
            Log.w(TAG, "syncSourceUrls failed: ${e.message}")
            emptyList()
        }
    }

    private fun build(chain: Chain, url: String): Web3j {
        val builder = HttpService.getOkHttpClientBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)

        if (chain == Chain.SafeFour || chain == Chain.SafeFourTestNet) {
            // anwang.com cert chain is incomplete for Android trust store.
            TrustAllSsl.apply(builder)
        }

        Log.d(TAG, "connect ${chain} -> $url")
        return Web3j.build(HttpService(url, builder.build()))
    }
}
