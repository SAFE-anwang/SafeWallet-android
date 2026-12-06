package io.horizontalsystems.bankwallet.modules.safe4.node.safe3

import com.anwang.safewallet.safekit.netwok.RetrofitUtils
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import io.horizontalsystems.walletkit.modules.safe4.CustomToken
import io.horizontalsystems.ethereumkit.core.retryWhenError
import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.ethereumkit.network.EtherscanService
import io.reactivex.Single
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import java.util.logging.Logger

class Safe3TestCoinService() {

    private val logger = Logger.getLogger("Safe3TestCoinService")
    private val service: GetTestCoinServiceApi
    private val gson: Gson

    private val url: String = if (Chain.SafeFour.isSafe4TestNetId) "https://safe4testnet.anwang.com/" else "https://safe4.anwang.com/"

    init {
        gson = GsonBuilder()
            .setLenient()
            .create()

        service = RetrofitUtils.build(url).create(GetTestCoinServiceApi::class.java)
    }

    fun getTestCoin(address: String): Single<GetSafe3TestCoinViewModel.GetResult> {
        return service.getTestCoin(mapOf("address" to address)).map {
            parseResponse(it)
        }.retryWhenError(RequestError.RateLimitExceed::class)
    }

    private fun parseResponse(response: JsonElement): GetSafe3TestCoinViewModel.GetResult {
        try {
            val responseObj = response.asJsonObject
            val status = responseObj["code"].asJsonPrimitive.asString == "0"
            val message = responseObj["message"].asJsonPrimitive.asString

            if (!status) {
                return GetSafe3TestCoinViewModel.GetResult(status, message, null)
            }
            val data: GetSafe3TestCoinViewModel.Data = gson.fromJson(responseObj["data"], object : TypeToken<GetSafe3TestCoinViewModel.Data>() {}.type)
            return GetSafe3TestCoinViewModel.GetResult(status, message, data)
            /*val responseObj = response.asJsonObject
            return gson.fromJson(
                responseObj,
                object : TypeToken<Map<String, String>>() {}.type
            )*/
        } catch (rateLimitExceeded: EtherscanService.RequestError.RateLimitExceed) {
            throw rateLimitExceeded
        } catch (err: Throwable) {
            throw EtherscanService.RequestError.ResponseError("Unexpected response: $response")
        }
    }

    fun getToken(): Single<List<CustomToken>> {
        return service.getToken().map {
            parseToken(it)
        }.retryWhenError(RequestError.RateLimitExceed::class)
    }


    private fun parseToken(response: JsonElement): List<CustomToken> {
        try {
            val tokensArray = response.asJsonObject.getAsJsonArray("tokens") ?: return emptyList()
            // API returns chainId/decimals as numbers; CustomToken (Room) stores them as String.
            // Direct Gson mapping throws JsonSyntaxException and leaves SRC20 资产管理 empty.
            return tokensArray.mapNotNull { element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val address = obj.stringOrNull("address") ?: return@mapNotNull null
                CustomToken(
                    address = address,
                    symbol = obj.stringOrNull("symbol").orEmpty(),
                    creator = obj.stringOrNull("creator").orEmpty(),
                    chainId = obj.stringOrNumber("chainId").orEmpty(),
                    decimals = obj.stringOrNumber("decimals") ?: "18",
                    name = obj.stringOrNull("name").orEmpty(),
                    type = obj.intOrNull("type") ?: 0,
                    logoURI = obj.stringOrNull("logoURI").orEmpty(),
                    version = obj.stringOrNull("version").orEmpty()
                )
            }
        } catch (rateLimitExceeded: EtherscanService.RequestError.RateLimitExceed) {
            throw rateLimitExceeded
        } catch (err: Throwable) {
            throw EtherscanService.RequestError.ResponseError("Unexpected response: $response")
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val el = get(key) ?: return null
        if (el.isJsonNull) return null
        return el.asString
    }

    private fun JsonObject.stringOrNumber(key: String): String? {
        val el = get(key) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        val primitive = el.asJsonPrimitive
        return when {
            primitive.isString -> primitive.asString
            primitive.isNumber -> primitive.asNumber.toString()
            else -> null
        }
    }

    private fun JsonObject.intOrNull(key: String): Int? {
        val el = get(key) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return try {
            el.asInt
        } catch (_: Exception) {
            null
        }
    }

    open class RequestError(message: String? = null) : Exception(message ?: "") {
        class ResponseError(message: String) : RequestError(message)
        class RateLimitExceed : RequestError()
    }

    private interface GetTestCoinServiceApi {
        @POST("/5005/get_test_coin")
        fun getTestCoin(@Body body: Map<String, String>): Single<JsonElement>

        @GET("/list/token")
        fun getToken(): Single<JsonElement>
    }
}