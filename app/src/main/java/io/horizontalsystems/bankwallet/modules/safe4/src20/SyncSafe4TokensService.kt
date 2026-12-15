package io.horizontalsystems.bankwallet.modules.safe4.src20

import android.util.Log
import com.tencent.mmkv.MMKV
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.customCoinUid
import io.horizontalsystems.walletkit.core.managers.AdapterManager
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.walletkit.modules.safe4.CustomToken
import io.horizontalsystems.bankwallet.modules.safe4.node.safe3.Safe3TestCoinService
import io.horizontalsystems.ethereumkit.core.EthereumKit
import io.horizontalsystems.ethereumkit.decorations.Constants
import io.horizontalsystems.marketkit.SafeExtend
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Coin
import io.horizontalsystems.marketkit.models.TokenEntity
import io.horizontalsystems.marketkit.models.TokenQuery
import io.horizontalsystems.marketkit.models.TokenType
import io.reactivex.Observable
import io.reactivex.subjects.PublishSubject

/**
 * 同步 SAFE4 SRC20 列表到本地。
 *
 * 币种管理可见性：
 * - 仅「已推广」（logoURI 非空）进入币种管理列表 / 可按名称搜索；
 * - 未设置 logo 的发行代币（含本人发行）不进入币种管理、不可按名称搜索；
 * - 仍可通过「添加代币」填写合约地址手动加入余额列表。
 * SRC20 管理页仍展示本人全部发行资产（含未推广）。
 */
class SyncSafe4TokensService(
    val srC20Service: SRC20Service,
    val evmKit: EthereumKit
) {

    var cache: List<CustomToken>? = null
    private val customTokenSubject = PublishSubject.create<List<CustomToken>?>()
    val customTokenObservable: Observable<List<CustomToken>?> get() = customTokenSubject

    private val myAddress: String
        get() = evmKit.receiveAddress.hex.lowercase()

    fun getCache() {
        cache = App.appDatabase.customTokenDao().getAll()
            .filter { it.creator.equals(myAddress, ignoreCase = true) }
        cache?.let {
            customTokenSubject.onNext(it)
        }
    }

    fun getTokens(onComplete: (() -> Unit)? = null) {
        // Seed in-memory cache from DB so merge can preserve local logos / versions
        if (cache == null) {
            cache = App.appDatabase.customTokenDao().getAll()
                .filter { it.creator.equals(myAddress, ignoreCase = true) }
        }

        val service = Safe3TestCoinService()
        service.getToken()
            .map { tokens ->
                Log.d("DeployList", "list/token returned ${tokens.size} assets")
                tokens.forEach { saveLogo(it) }
                MMKV.defaultMMKV()?.putBoolean("DeleteDeployCoinPrice", true)
                (App.adapterManager as AdapterManager).preloadAdapters()

                val normalized = tokens.map { it.copy(address = it.address.lowercase()) }
                val mine = normalized.filter { it.creator.equals(myAddress, ignoreCase = true) }
                val promoted = normalized.filter { isPromoted(it) }
                val unpromoted = normalized.filter { !isPromoted(it) }

                // 未推广：移出币种管理（marketKit）；已手动启用的保留元数据
                unpromoted.forEach { removeFromCoinManager(it) }

                // 已推广写入本地注册表（供搜索可见性判断）
                promoted.forEach { tokenInfo ->
                    App.appDatabase.customTokenDao().insert(tokenInfo)
                }

                Constants.deployContracts = mine.map { it.address.lowercase() }
                val mineAddresses = mine.map { it.address.lowercase() }.toSet()

                // 删除本钱包已不再存在的发行资产
                cache?.forEach { cached ->
                    if (cached.address.lowercase() !in mineAddresses) {
                        App.appDatabase.customTokenDao().delete(cached.address)
                        removeFromMarketKit(cached.address)
                    }
                }

                // 更新本钱包发行资产 LOGO（接口有远程 URL 时覆盖）
                mine.forEach {
                    if (it.logoURI.isNotEmpty()) {
                        App.appDatabase.customTokenDao().updateLogo(it.logoURI, it.address)
                    }
                }

                val enrichedMine = mine.map { token ->
                    val cacheToken = getCacheToken(token.address)
                    var merged = when {
                        cacheToken == null || cacheToken.version.isNullOrEmpty() -> {
                            val version = srC20Service.getVersion(token.address, token.chainId)
                            if (version != null) token.copy(version = version) else token
                        }
                        // Keep cached version; refresh metadata from API
                        else -> token.copy(
                            version = cacheToken.version,
                            logoURI = token.logoURI.takeIf { it.isNotBlank() } ?: cacheToken.logoURI
                        )
                    }
                    // Don't let empty /list/token logoURI wipe a just-promoted local icon
                    if (merged.logoURI.isNullOrBlank()) {
                        val tokenQuery = TokenQuery(
                            BlockchainType.SafeFour,
                            TokenType.Eip20(token.address.lowercase())
                        )
                        val localLogo = SyncSafe4Tokens.getLogo(tokenQuery.customCoinUid)
                        if (!localLogo.isNullOrBlank()) {
                            merged = merged.copy(logoURI = localLogo)
                        }
                    }
                    merged
                }

                SyncResult(enrichedMine, promoted)
            }
            .subscribeIO({ result ->
                // SRC20 管理：保留本人全部发行记录（含未推广）
                App.appDatabase.customTokenDao().insert(result.mine)
                customTokenSubject.onNext(result.mine)

                // 币种管理：仅已推广可搜可见；写入 MarketKit + MMKV 缓存
                result.promoted.forEach { addToken(it) }
                // Re-seed official SAFE SRC20 (0x…1101) under safe4-coin after sync
                // (older builds deleted that TokenEntity when cleaning unpromoted assets).
                App.marketKit.ensureSafeFourDisplay()
                Log.d(
                    "DeployList",
                    "cached mine=${result.mine.size} promoted=${result.promoted.size}"
                )
                onComplete?.invoke()
            }) {
                Log.e("DeployList", "getTokens failed", it)
                // Keep cache (if any) visible; avoid leaving the manager stuck on null forever.
                if (cache == null) {
                    customTokenSubject.onNext(emptyList())
                }
                onComplete?.invoke()
            }?.let {
            }
    }

    fun addToken(tokenInfo: CustomToken) {
        val address = tokenInfo.address.lowercase()
        // Official WSAFE stays under built-in safe4-coin — never as custom-safe4-coin|eip20:…
        if (SafeExtend.isSafeWsafe(address) || SafeExtend.isSafeUsdt(address)) {
            App.marketKit.ensureSafeFourDisplay()
            return
        }
        val tokenQuery = TokenQuery(BlockchainType.SafeFour, TokenType.Eip20(address))
        val coinUid = tokenQuery.customCoinUid
        // Prefer API https logoURI (list/token); keep local file only as fallback.
        val logo = tokenInfo.logoURI.takeIf { it.startsWith("http") }
            ?: SyncSafe4Tokens.getLogo(coinUid)?.takeIf { it.isNotBlank() }
            ?: tokenInfo.logoURI.takeIf { it.isNotBlank() }
        val coin = Coin(
            uid = coinUid,
            name = tokenInfo.name,
            code = tokenInfo.symbol,
            marketCapRank = null,
            coinGeckoId = null,
            image = logo
        )
        App.marketKit.removeTokenEntity(coinUid, address)
        App.marketKit.insertCoin(coin)
        App.marketKit.insertTokenEntity(
            TokenEntity(
                coinUid,
                "safe4-coin",
                "eip20",
                tokenInfo.decimals.toIntOrNull() ?: 18,
                address
            )
        )
        if (!logo.isNullOrBlank()) {
            MMKV.defaultMMKV()?.putString(coinUid.lowercase(), logo)
        }
    }

    /** 是否已推广：接口 logoURI，或本地已缓存图标（刚推广 /list/token 尚未索引） */
    private fun isPromoted(token: CustomToken): Boolean {
        if (!token.logoURI.isNullOrBlank()) return true
        val tokenQuery = TokenQuery(
            BlockchainType.SafeFour,
            TokenType.Eip20(token.address.lowercase())
        )
        return !SyncSafe4Tokens.getLogo(tokenQuery.customCoinUid).isNullOrBlank()
    }

    private fun removeFromCoinManager(tokenInfo: CustomToken) {
        val address = tokenInfo.address.lowercase()
        // Never strip built-in Safe4 rows (WSAFE / USDT) from coin manager.
        if (SafeExtend.isSafeWsafe(address) || SafeExtend.isSafeUsdt(address)) {
            App.marketKit.ensureSafeFourDisplay()
            return
        }
        val manuallyEnabled = App.walletManager.activeWallets.any { wallet ->
            val type = wallet.token.type
            type is TokenType.Eip20 &&
                type.address.equals(address, ignoreCase = true) &&
                wallet.token.blockchainType == BlockchainType.SafeFour
        }
        if (!manuallyEnabled) {
            removeFromMarketKit(address)
        }
        // 未推广他人资产不进注册表；本人发行仍由后续 insert(mine) 写入，供 SRC20 管理使用
        if (!tokenInfo.creator.equals(myAddress, ignoreCase = true)) {
            App.appDatabase.customTokenDao().delete(address)
        }
    }

    private fun removeFromMarketKit(address: String) {
        val normalized = address.lowercase()
        if (SafeExtend.isSafeWsafe(normalized) || SafeExtend.isSafeUsdt(normalized)) {
            App.marketKit.ensureSafeFourDisplay()
            return
        }
        val tokenQuery = TokenQuery(BlockchainType.SafeFour, TokenType.Eip20(normalized))
        // Only remove the custom-* row. Do not touch coinUid "safe4-coin" —
        // that path previously wiped the official WSAFE TokenEntity (0x…1101).
        App.marketKit.removeTokenEntity(tokenQuery.customCoinUid, normalized)
        App.marketKit.deleteCoin(tokenQuery.customCoinUid)
    }

    private fun saveLogo(tokenInfo: CustomToken) {
        val tokenQuery = TokenQuery(BlockchainType.SafeFour, TokenType.Eip20(tokenInfo.address.lowercase()))
        val coinUid = tokenQuery.customCoinUid
        SafeExtend.deployCoinHash[coinUid] = tokenInfo.name
        if (!tokenInfo.logoURI.isNullOrBlank()) {
            val key = coinUid.lowercase()
            // Keep the API URL as-is (checksum case in path matters on anwang static host).
            // Always overwrite with http(s) so stale file:// from promote doesn't stick.
            if (tokenInfo.logoURI.startsWith("http")) {
                MMKV.defaultMMKV()?.putString(key, tokenInfo.logoURI)
            } else {
                val current = MMKV.defaultMMKV()?.getString(key, null)
                if (current.isNullOrBlank()) {
                    MMKV.defaultMMKV()?.putString(key, tokenInfo.logoURI)
                }
            }
        }
        if (MMKV.defaultMMKV()?.getBoolean("DeleteDeployCoinPrice", false) == false) {
            App.marketKit.deletePrice(coinUid.lowercase())
        }
    }

    private fun getCacheToken(address: String): CustomToken? {
        if (cache.isNullOrEmpty()) return null
        return cache?.find { it.address.equals(address, ignoreCase = true) }
    }

    private data class SyncResult(
        val mine: List<CustomToken>,
        val promoted: List<CustomToken>,
    )
}
