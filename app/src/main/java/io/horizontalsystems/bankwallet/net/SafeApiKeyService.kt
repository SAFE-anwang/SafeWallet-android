package io.horizontalsystems.bankwallet.net

import com.anwang.safewallet.safekit.netwok.RetrofitUtils
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import io.horizontalsystems.bankwallet.modules.safe4.kchart.KChartData
import io.horizontalsystems.bankwallet.modules.safe4.safeprice.MarketPrice
import io.horizontalsystems.ethereumkit.core.retryWhenError
import io.horizontalsystems.ethereumkit.network.EtherscanService
import io.reactivex.Single
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.logging.Logger

/**
 * Safe4-specific APIs (not HS MarketKit).
 *
 * - apiKeys / rpc services: safewallet.anwang.com (requires x-auth)
 * - market prices / klines: safe4.anwang.com (same host as Safe4KChartService)
 *
 * Native SAFE4 (`safe4-coin`) spot price is NOT here — it comes from
 * MarketKit HsProvider.getSafeCoinPrices → safewallet.anwang.com/v1/coins?uids=safe-anwang
 */
class SafeApiKeyService(
    val isTest: Boolean = false
) {

    private val logger = Logger.getLogger("SafeApiService")
    private val walletService: WalletApi
    private val marketService: MarketApi
    private val gson: Gson

    private val walletUrl: String = if (isTest)
        "https://safe4testnet.anwang.com/"
    else
        "https://safewallet.anwang.com/"

    private val marketUrl: String = if (isTest)
        "https://safe4testnet.anwang.com/"
    else
        "https://safe4.anwang.com/"

    private val walletAuthHeaders = mapOf("x-auth" to "KLFD&*jk42klO)dskdak#@")

    init {
        gson = GsonBuilder()
            .setLenient()
            .create()

        walletService = RetrofitUtils.build(walletUrl, walletAuthHeaders).create(WalletApi::class.java)
        marketService = RetrofitUtils.build(marketUrl).create(MarketApi::class.java)
    }

    fun getRpcEndpoint(): Single<List<RpcEndpoint>> {
        return walletService.getRpcEndpoint().map {
            parseResponse(it)
        }.retryWhenError(RequestError.RateLimitExceed::class)
    }

    fun getApiKey(): Single<List<ApiKey>> {
        return walletService.getApiKey().map {
            parseApiKeyResponse(it)
        }.retryWhenError(RequestError.RateLimitExceed::class)
    }

    fun getKChart(token0: String, token1: String, interval: String): Single<List<KChartData>> {
        return marketService.getKChart(token0, token1, interval).map {
            parseKLineResponse(it)
        }.retryWhenError(RequestError.RateLimitExceed::class)
    }

    fun getPrice(): Single<List<MarketPrice>> {
        return marketService.getPrice().map {
            parsePriceResponse(it)
        }.retryWhenError(RequestError.RateLimitExceed::class)
    }

    private fun parseResponse(response: JsonElement): List<RpcEndpoint> {
        try {
            val responseObj = response.asJsonArray
            return gson.fromJson(
                responseObj,
                object : TypeToken<List<RpcEndpoint>>() {}.type
            )
        } catch (rateLimitExceeded: EtherscanService.RequestError.RateLimitExceed) {
            throw rateLimitExceeded
        } catch (err: Throwable) {
            throw EtherscanService.RequestError.ResponseError("Unexpected response: $response")
        }
    }

    private fun parseApiKeyResponse(response: JsonElement): List<ApiKey> {
        try {
            val responseObj = response.asJsonArray
            return gson.fromJson(
                responseObj,
                object : TypeToken<List<ApiKey>>() {}.type
            )
        } catch (rateLimitExceeded: EtherscanService.RequestError.RateLimitExceed) {
            throw rateLimitExceeded
        } catch (err: Throwable) {
            throw EtherscanService.RequestError.ResponseError("Unexpected response: $response")
        }
    }

    private fun parseKLineResponse(response: JsonElement): List<KChartData> {
        try {
            val responseObj = response.asJsonArray
            return gson.fromJson(
                responseObj,
                object : TypeToken<List<KChartData>>() {}.type
            )
        } catch (rateLimitExceeded: EtherscanService.RequestError.RateLimitExceed) {
            throw rateLimitExceeded
        } catch (err: Throwable) {
            throw EtherscanService.RequestError.ResponseError("Unexpected response: $response")
        }
    }

    private fun parsePriceResponse(response: JsonElement): List<MarketPrice> {
        try {
            if (!response.isJsonArray) {
                throw EtherscanService.RequestError.ResponseError("Unexpected response: $response")
            }
            return gson.fromJson(
                response.asJsonArray,
                object : TypeToken<List<MarketPrice>>() {}.type
            )
        } catch (rateLimitExceeded: EtherscanService.RequestError.RateLimitExceed) {
            throw rateLimitExceeded
        } catch (err: Throwable) {
            throw EtherscanService.RequestError.ResponseError("Unexpected response: $response")
        }
    }

    open class RequestError(message: String? = null) : Exception(message ?: "") {
        class ResponseError(message: String) : RequestError(message)
        class RateLimitExceed : RequestError()
    }

    private interface WalletApi {
        @GET("/v1/evm/rpc/services")
        fun getRpcEndpoint(): Single<JsonElement>

        @GET("/v1/apiKeys")
        fun getApiKey(): Single<JsonElement>
    }

    private interface MarketApi {
        @GET("/list/market/klines")
        fun getKChart(
            @Query("token0") token0: String,
            @Query("token1") token1: String,
            @Query("interval") interval: String,
        ): Single<JsonElement>

        @GET("/list/market/prices")
        fun getPrice(): Single<JsonElement>
    }

    data class RpcEndpoint(
        val id: Int,
        val endpoint: String,
        val network: String,
        val networkId: Int,
        val type: String
    )

    data class ApiKey(
        val name: String,
        val key: List<String>
    )
}
