package io.horizontalsystems.walletkit.modules.swap.liquidity.util

import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.walletkit.core.App
import org.web3j.protocol.Web3j
import org.web3j.protocol.http.HttpService

object Connect {
    private const val BSC_ENDPOINT = "https://bsc-dataseed.binance.org/"
    private const val SAFE4_ENDPOINT = "https://safe4.anwang.com/rpc"
    private const val SAFE4_TESTNET_ENDPOINT = "https://safe4testnet.anwang.com/rpc"

    @JvmStatic
    fun connect(chain: Chain): Web3j {
        val builder = HttpService.getOkHttpClientBuilder()
        val url = when (chain) {
            Chain.Ethereum -> App.appConfigProvider.blocksDecodedEthereumRpc
            Chain.BinanceSmartChain -> BSC_ENDPOINT
            Chain.SafeFour -> SAFE4_ENDPOINT
            Chain.SafeFourTestNet -> SAFE4_TESTNET_ENDPOINT
            else -> error("Unsupported chain for Connect: $chain")
        }
        return Web3j.build(HttpService(url, builder.build()))
    }
}
