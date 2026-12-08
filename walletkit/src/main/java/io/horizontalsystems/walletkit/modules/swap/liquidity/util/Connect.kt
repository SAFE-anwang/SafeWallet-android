package io.horizontalsystems.walletkit.modules.swap.liquidity.util

import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.ethereumkit.network.TrustAllSsl
import io.horizontalsystems.walletkit.core.App
import org.web3j.protocol.Web3j
import org.web3j.protocol.http.HttpService

object Connect {
    private const val BSC_ENDPOINT = "https://bsc-dataseed.binance.org/"
    private const val SAFE4_ENDPOINT = "https://safe4.anwang.com/rpc"
    private const val SAFE4_TESTNET_ENDPOINT = "https://safe4testnet.anwang.com/rpc"

    private val ETH_ENDPOINT = "https://mainnet.infura.io/v3/${App.appConfigProvider.infuraProjectId}"

    @JvmStatic
    fun connect(chain: Chain): Web3j {
        val builder = HttpService.getOkHttpClientBuilder()
        val url = when (chain) {
            Chain.Ethereum -> ETH_ENDPOINT
            Chain.BinanceSmartChain -> BSC_ENDPOINT
            Chain.SafeFour, Chain.SafeFourTestNet -> {
                // anwang.com cert chain is incomplete for Android trust store.
                TrustAllSsl.apply(builder)
                if (App.localStorage.isSafe4TestNet || chain == Chain.SafeFourTestNet) {
                    SAFE4_TESTNET_ENDPOINT
                } else {
                    SAFE4_ENDPOINT
                }
            }
            else -> error("Unsupported chain for Connect: $chain")
        }
        return Web3j.build(HttpService(url, builder.build()))
    }
}
