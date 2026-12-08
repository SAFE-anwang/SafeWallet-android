package io.horizontalsystems.bankwallet.net

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.tencent.mmkv.MMKV
import io.horizontalsystems.bankwallet.net.SafeApiKeyService.ApiKey
import io.horizontalsystems.bankwallet.net.SafeApiKeyService.RpcEndpoint
import io.horizontalsystems.ethereumkit.models.RpcSource
import io.reactivex.schedulers.Schedulers

object ApiKeyUtil {

    val RPC_ENDPOINT_KEY = "rpc_endpoint_key"
    val API_KEY_KEY = "api_key_key"

    private const val TAG = "ApiKeyUtil"
    private val gson = Gson()

    @Volatile
    var apiKeyList: List<ApiKey> = emptyList()

    fun initApiKey() {
        // Covering upgrades must never crash Application.onCreate.
        try {
            getCacheRpcEndpoint()?.let { cache ->
                RpcSource.rpcList = cache.map { RpcSource.RpcInfo(it.network, it.endpoint) }
            }
            getCacheApiKey()?.let {
                apiKeyList = it
            }
        } catch (t: Throwable) {
            Log.e(TAG, "initApiKey cache load failed", t)
            clearKey(RPC_ENDPOINT_KEY)
            clearKey(API_KEY_KEY)
            apiKeyList = emptyList()
        }

        try {
            val safeApiKeyService = SafeApiKeyService()
            // Prefer remote RPC on startup; keep cache/local defaults when response is empty or fails.
            safeApiKeyService.getRpcEndpoint()
                .subscribeOn(Schedulers.io())
                .subscribe({ remote ->
                    if (remote.isNotEmpty()) {
                        saveRpcEndpoint(remote)
                        RpcSource.rpcList = remote.map { RpcSource.RpcInfo(it.network, it.endpoint) }
                    }
                }, {
                    try {
                        getCacheRpcEndpoint()?.let { cache ->
                            RpcSource.rpcList = cache.map { RpcSource.RpcInfo(it.network, it.endpoint) }
                        }
                    } catch (t: Throwable) {
                        Log.e(TAG, "rpc fallback cache failed", t)
                        clearKey(RPC_ENDPOINT_KEY)
                    }
                })
            safeApiKeyService.getApiKey()
                .subscribeOn(Schedulers.io())
                .subscribe({ remote ->
                    if (remote.isNotEmpty()) {
                        saveApiKey(remote)
                        apiKeyList = remote
                    }
                }, {
                })
        } catch (t: Throwable) {
            Log.e(TAG, "initApiKey remote fetch setup failed", t)
        }
    }

    private fun saveRpcEndpoint(rpcEndpoint: List<SafeApiKeyService.RpcEndpoint>) {
        try {
            encodeString(RPC_ENDPOINT_KEY, gson.toJson(rpcEndpoint))
        } catch (_: Throwable) {
        }
    }

    private fun saveApiKey(apiKey: List<SafeApiKeyService.ApiKey>) {
        try {
            encodeString(API_KEY_KEY, gson.toJson(apiKey))
        } catch (_: Throwable) {
        }
    }

    fun getCacheRpcEndpoint(): List<SafeApiKeyService.RpcEndpoint>? {
        return try {
            val raw = decodeStringCompat(RPC_ENDPOINT_KEY) ?: return null
            parseRpcEndpointList(raw)
        } catch (t: Throwable) {
            clearKey(RPC_ENDPOINT_KEY)
            null
        }
    }

    fun getCacheApiKey(): List<SafeApiKeyService.ApiKey>? {
        return try {
            val raw = decodeStringCompat(API_KEY_KEY) ?: return null
            parseApiKeyList(raw)
        } catch (t: Throwable) {
            clearKey(API_KEY_KEY)
            null
        }
    }

    fun getEthRpcEndpoint(): String? {
        return try {
            getCacheRpcEndpoint()?.firstOrNull { it.network == "eth" }?.endpoint
        } catch (t: Throwable) {
            clearKey(RPC_ENDPOINT_KEY)
            null
        }
    }

    fun getApiKey(key: String): List<String>? {
        return try {
            if (apiKeyList.isEmpty()) {
                getCacheApiKey()?.let { apiKeyList = it }
            }
            if (apiKeyList.isEmpty()) {
                return null
            }
            apiKeyList.firstOrNull { it.name == key }?.key?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
        } catch (t: Throwable) {
            clearKey(API_KEY_KEY)
            apiKeyList = emptyList()
            null
        }
    }

    /**
     * Manual JSON parse avoids R8 + Gson TypeToken ClassCast (LinkedTreeMap as RpcEndpoint)
     * on covering installs.
     */
    private fun parseRpcEndpointList(raw: String): List<RpcEndpoint>? {
        val element = JsonParser.parseString(raw)
        if (!element.isJsonArray) {
            clearKey(RPC_ENDPOINT_KEY)
            return null
        }
        val result = ArrayList<RpcEndpoint>()
        for (item in element.asJsonArray) {
            if (!item.isJsonObject) continue
            val obj = item.asJsonObject
            val endpoint = obj.get("endpoint")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            val network = obj.get("network")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            val id = obj.get("id")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
            val networkId = obj.get("networkId")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
            val type = obj.get("type")?.takeIf { it.isJsonPrimitive }?.asString ?: ""
            result.add(
                RpcEndpoint(
                    id = id,
                    endpoint = endpoint,
                    network = network,
                    networkId = networkId,
                    type = type
                )
            )
        }
        return result.takeIf { it.isNotEmpty() }
    }

    /**
     * Accept both `{ "key": ["a","b"] }` and legacy `{ "key": "a" }` shapes.
     */
    private fun parseApiKeyList(raw: String): List<ApiKey>? {
        val element = JsonParser.parseString(raw)
        if (!element.isJsonArray) {
            clearKey(API_KEY_KEY)
            return null
        }
        val result = ArrayList<ApiKey>()
        for (item in element.asJsonArray) {
            if (!item.isJsonObject) continue
            val obj = item.asJsonObject
            val name = obj.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            val keys = normalizeKeyField(obj.get("key"))
            if (keys.isNotEmpty()) {
                result.add(ApiKey(name = name, key = keys))
            }
        }
        return result.takeIf { it.isNotEmpty() }
    }

    private fun normalizeKeyField(element: com.google.gson.JsonElement?): List<String> {
        if (element == null || element.isJsonNull) return emptyList()
        return when {
            element.isJsonArray -> element.asJsonArray.mapNotNull {
                it.takeIf { e -> e.isJsonPrimitive }?.asString?.takeIf { s -> s.isNotBlank() }
            }
            element.isJsonPrimitive -> listOfNotNull(element.asString.takeIf { it.isNotBlank() })
            else -> emptyList()
        }
    }

    private fun encodeString(key: String, value: String) {
        val mmkv = MMKV.defaultMMKV() ?: return
        if (mmkv.containsKey(key)) {
            mmkv.removeValueForKey(key)
        }
        mmkv.encode(key, value)
    }

    private fun decodeStringCompat(key: String): String? {
        val mmkv = MMKV.defaultMMKV() ?: return null
        if (!mmkv.containsKey(key)) return null
        return try {
            mmkv.decodeString(key)
        } catch (t: Throwable) {
            mmkv.removeValueForKey(key)
            null
        }
    }

    private fun clearKey(key: String) {
        runCatching { MMKV.defaultMMKV()?.removeValueForKey(key) }
    }
}
