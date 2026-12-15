package io.horizontalsystems.walletkit.core.managers

import android.content.Context
import io.horizontalsystems.walletkit.core.InvalidAuthTokenException
import io.horizontalsystems.walletkit.core.NoAuthTokenException
import io.horizontalsystems.walletkit.core.customCoinPrefix
import io.horizontalsystems.marketkit.MarketKit
import io.horizontalsystems.marketkit.SafeExtend
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.SyncInfo
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Coin
import io.horizontalsystems.marketkit.models.CoinPrice
import io.horizontalsystems.marketkit.models.HsPeriodType
import io.horizontalsystems.marketkit.models.HsPointTimePeriod
import io.horizontalsystems.marketkit.models.HsTimePeriod
import io.horizontalsystems.marketkit.models.MarketInfo
import io.horizontalsystems.marketkit.models.NftTopCollection
import io.horizontalsystems.marketkit.models.Stock
import io.horizontalsystems.marketkit.models.TokenEntity
import io.horizontalsystems.marketkit.models.TokenQuery
import io.horizontalsystems.marketkit.models.Vault
import io.horizontalsystems.subscriptions.core.UserSubscriptionManager
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import retrofit2.HttpException
import retrofit2.Response
import java.math.BigDecimal

class MarketKitWrapper(
    context: Context,
    hsApiBaseUrl: String,
    hsApiKey: String,
    newsApiKey: String,
    appVersion: String = run {
        val pkg = context.packageName
        try {
            context.packageManager.getPackageInfo(pkg, 0).versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    },
    appId: String? = null,
) {
    val userSubscriptionManager = UserSubscriptionManager

    private val marketKit: MarketKit by lazy {
        MarketKit.getInstance(
            context = context,
            hsApiBaseUrl = hsApiBaseUrl,
            hsApiKey = hsApiKey,
            newsApiKey = newsApiKey,
            appVersion = appVersion,
            appId = appId,
        )
    }

    private suspend fun <T> requestWithAuthToken(f: suspend (String) -> T): T {
        val authToken = userSubscriptionManager.authToken ?: throw NoAuthTokenException()
        try {
            return f.invoke(authToken)
        } catch (error: HttpException) {
            if (error.code() == 401 || error.code() == 403) {
                userSubscriptionManager.authToken = null
                throw InvalidAuthTokenException()
            }
            throw error
        }
    }

    private fun <T> neverFlow(): Flow<T> = flow { awaitCancellation() }

    // Coins

    val fullCoinsUpdatedObservable: SharedFlow<Unit>
        get() = marketKit.fullCoinsUpdatedObservable

    fun topFullCoins(limit: Int = 20) = marketKit.topFullCoins(limit)

    fun fullCoins(filter: String, limit: Int = 20) = marketKit.fullCoins(filter, limit)

    fun fullCoins(coinUids: List<String>) = marketKit.fullCoins(coinUids)

    fun fullCoinsByCoinCode(coinCodes: List<String>) = marketKit.fullCoinsByCoinCodes(coinCodes)

    fun allCoins() = marketKit.allCoins()

    fun token(query: TokenQuery) = marketKit.token(query)

    fun tokens(queries: List<TokenQuery>) = marketKit.tokens(queries)

    fun tokens(reference: String) = marketKit.tokens(reference)

    fun tokens(blockchainType: BlockchainType, filter: String, limit: Int = 20) = marketKit.tokens(blockchainType, filter, limit)

    fun allBlockchains() = marketKit.allBlockchains()

    fun blockchains(uids: List<String>) = marketKit.blockchains(uids)

    fun blockchain(uid: String) = marketKit.blockchain(uid)

    suspend fun marketInfosSingle(top: Int, currencyCode: String, defi: Boolean) = marketKit.marketInfosSingle(top, currencyCode, defi)

    suspend fun categoriesSingle() = marketKit.categoriesSingle()

    suspend fun advancedMarketInfosSingle(top: Int = 250, currencyCode: String) = marketKit.advancedMarketInfosSingle(top, currencyCode)

    suspend fun marketInfosSingle(coinUids: List<String>, currencyCode: String): List<MarketInfo> =
        marketKit.marketInfosSingle(coinUids.removeCustomCoins(), currencyCode)

    suspend fun marketInfosSingle(categoryUid: String, currencyCode: String) = marketKit.marketInfosSingle(categoryUid, currencyCode)

    suspend fun marketInfoOverviewSingle(
        coinUid: String,
        currencyCode: String,
        language: String,
        roiUids: List<String>,
        roiPeriods: List<HsTimePeriod>
    ) = marketKit.marketInfoOverviewSingle(coinUid, currencyCode, language, roiUids, roiPeriods)

    suspend fun analyticsSingle(coinUid: String, currencyCode: String) =
        requestWithAuthToken { marketKit.analyticsSingle(it, coinUid, currencyCode) }

    suspend fun analyticsPreviewSingle(coinUid: String, addresses: List<String>) = marketKit.analyticsPreviewSingle(coinUid, addresses)

    suspend fun safeAnalyticsSingle(coinUid: String, currencyCode: String) =
        requestWithAuthToken { marketKit.safeAnalyticsSingle(it, coinUid, currencyCode) }

    suspend fun safeAnalyticsPreviewSingle(coinUid: String, addresses: List<String>) =
        marketKit.safeAnalyticsPreviewSingle(coinUid, addresses)

    suspend fun marketInfoTvlSingle(coinUid: String, currencyCode: String, timePeriod: HsTimePeriod) =
        marketKit.marketInfoTvlSingle(coinUid, currencyCode, timePeriod)

    suspend fun marketInfoGlobalTvlSingle(chain: String, currencyCode: String, timePeriod: HsTimePeriod) =
        marketKit.marketInfoGlobalTvlSingle(chain, currencyCode, timePeriod)

    suspend fun defiMarketInfosSingle(currencyCode: String) = marketKit.defiMarketInfosSingle(currencyCode)

    // Categories

    suspend fun coinCategoriesSingle(currencyCode: String) = marketKit.coinCategoriesSingle(currencyCode)

    suspend fun coinCategoryMarketPointsSingle(categoryUid: String, interval: HsTimePeriod, currencyCode: String) =
        marketKit.coinCategoryMarketPointsSingle(categoryUid, interval, currencyCode)

    fun sync() = marketKit.sync()

    // Coin Prices

    private val String.isCustomCoin: Boolean
        get() = startsWith(TokenQuery.customCoinPrefix)

    // Keep Safe4 custom SRC20 uids (custom-safe4-coin|eip20:...) in price sync; strip other customs
    private fun List<String>.removeCustomCoins(): List<String> =
        filterNot { it.isCustomCoin && !it.isSafeCoin() }

    fun refreshCoinPrices(currencyCode: String) = marketKit.refreshCoinPrices(currencyCode)

    fun coinPrice(coinUid: String, currencyCode: String): CoinPrice? {
        if (coinUid.isCustomCoin && !coinUid.isSafeCoin()) return null
        return marketKit.coinPrice(coinUid, currencyCode)
            ?: aliasSafe4Price(coinUid, currencyCode)
    }

    fun coinPriceMap(coinUids: List<String>, currencyCode: String): Map<String, CoinPrice> {
        val coinUidsNoCustom = coinUids.removeCustomCoins() + listOf(
            SafeExtend.SAFE4_ERC_COIN_UID,
            SafeExtend.SAFE4_MATIC_COIN_UID,
            SafeExtend.SAFE4_BEP20_COIN_UID
        )
        if (coinUidsNoCustom.isEmpty()) return mapOf()
        val map = marketKit.coinPriceMap(coinUidsNoCustom, currencyCode).toMutableMap()
        // Native Safe4 shares Safe market feed with safe-coin (BEP20/ERC20); fill gaps
        fillSafe4Alias(map, "safe4-coin", currencyCode)
        fillSafe4Alias(map, SafeExtend.SAFE4_ERC_COIN_UID, currencyCode)
        fillSafe4Alias(map, SafeExtend.SAFE4_MATIC_COIN_UID, currencyCode)
        fillSafe4Alias(map, SafeExtend.SAFE4_BEP20_COIN_UID, currencyCode)
        return map
    }

    private fun aliasSafe4Price(coinUid: String, currencyCode: String): CoinPrice? {
        if (coinUid != "safe4-coin"
            && coinUid != SafeExtend.SAFE4_ERC_COIN_UID
            && coinUid != SafeExtend.SAFE4_MATIC_COIN_UID
            && coinUid != SafeExtend.SAFE4_BEP20_COIN_UID
        ) return null
        return marketKit.coinPrice("safe-coin", currencyCode)?.copy(coinUid = coinUid)
    }

    private fun fillSafe4Alias(
        map: MutableMap<String, CoinPrice>,
        coinUid: String,
        currencyCode: String
    ) {
        if (map[coinUid] != null) return
        val source = map["safe-coin"]
            ?: marketKit.coinPrice("safe-coin", currencyCode)
            ?: return
        map[coinUid] = source.copy(coinUid = coinUid)
    }

    fun coinPriceObservable(tag: String, coinUid: String, currencyCode: String): Flow<CoinPrice> =
        if (coinUid.isCustomCoin && !coinUid.isSafeCoin()) neverFlow()
        else marketKit.coinPriceObservable(tag, coinUid, currencyCode)

    fun coinPriceMapObservable(tag: String, coinUids: List<String>, currencyCode: String): Flow<Map<String, CoinPrice>> {
        val coinUidsNoCustom = coinUids.removeCustomCoins()
        return when {
            coinUidsNoCustom.isEmpty() -> neverFlow()
            else -> marketKit.coinPriceMapObservable(tag, coinUidsNoCustom, currencyCode).map { raw ->
                val map = raw.toMutableMap()
                fillSafe4Alias(map, "safe4-coin", currencyCode)
                fillSafe4Alias(map, SafeExtend.SAFE4_ERC_COIN_UID, currencyCode)
                fillSafe4Alias(map, SafeExtend.SAFE4_MATIC_COIN_UID, currencyCode)
                fillSafe4Alias(map, SafeExtend.SAFE4_BEP20_COIN_UID, currencyCode)
                map
            }
        }
    }

    // Coin Historical Price

    suspend fun coinHistoricalPriceSingle(coinUid: String, currencyCode: String, timestamp: Long): BigDecimal? =
        if (coinUid.isCustomCoin && !coinUid.isSafeCoin()) null
        else marketKit.coinHistoricalPriceSingle(coinUid, currencyCode, timestamp)

    fun coinHistoricalPrice(coinUid: String, currencyCode: String, timestamp: Long) =
        if (coinUid.isCustomCoin && !coinUid.isSafeCoin()) null
        else marketKit.coinHistoricalPrice(coinUid, currencyCode, timestamp)

    // Posts

    suspend fun postsSingle() = marketKit.postsSingle()

    // Market Tickers

    suspend fun marketTickersSingle(coinUid: String, currencyCode: String) = marketKit.marketTickersSingle(coinUid, currencyCode)

    // Details

    suspend fun tokenHoldersSingle(coinUid: String, blockchainUid: String) =
        requestWithAuthToken { marketKit.tokenHoldersSingle(it, coinUid, blockchainUid) }

    suspend fun treasuriesSingle(coinUid: String, currencyCode: String) = marketKit.treasuriesSingle(coinUid, currencyCode)

    suspend fun investmentsSingle(coinUid: String) = marketKit.investmentsSingle(coinUid)

    suspend fun coinReportsSingle(coinUid: String) = marketKit.coinReportsSingle(coinUid)

    // Pro Details

    suspend fun cexVolumesSingle(coinUid: String, currencyCode: String, timePeriod: HsTimePeriod) =
        marketKit.cexVolumesSingle(coinUid, currencyCode, timePeriod)

    suspend fun dexLiquiditySingle(coinUid: String, currencyCode: String, timePeriod: HsTimePeriod) =
        requestWithAuthToken { marketKit.dexLiquiditySingle(it, coinUid, currencyCode, timePeriod) }

    suspend fun dexVolumesSingle(coinUid: String, currencyCode: String, timePeriod: HsTimePeriod) =
        requestWithAuthToken { marketKit.dexVolumesSingle(it, coinUid, currencyCode, timePeriod) }

    suspend fun transactionDataSingle(coinUid: String, timePeriod: HsTimePeriod, platform: String?) =
        requestWithAuthToken { marketKit.transactionDataSingle(it, coinUid, timePeriod, platform) }

    suspend fun activeAddressesSingle(coinUid: String, timePeriod: HsTimePeriod) =
        requestWithAuthToken { marketKit.activeAddressesSingle(it, coinUid, timePeriod) }

    suspend fun cexVolumeRanksSingle(currencyCode: String) =
        requestWithAuthToken { marketKit.cexVolumeRanksSingle(it, currencyCode) }

    suspend fun dexVolumeRanksSingle(currencyCode: String) =
        requestWithAuthToken { marketKit.dexVolumeRanksSingle(it, currencyCode) }

    suspend fun dexLiquidityRanksSingle(currencyCode: String) =
        requestWithAuthToken { marketKit.dexLiquidityRanksSingle(it, currencyCode) }

    suspend fun activeAddressRanksSingle(currencyCode: String) =
        requestWithAuthToken { marketKit.activeAddressRanksSingle(it, currencyCode) }

    suspend fun transactionCountsRanksSingle(currencyCode: String) =
        requestWithAuthToken { marketKit.transactionCountsRanksSingle(it, currencyCode) }

    suspend fun revenueRanksSingle(currencyCode: String) =
        requestWithAuthToken { marketKit.revenueRanksSingle(it, currencyCode) }

    suspend fun feeRanksSingle(currencyCode: String) =
        requestWithAuthToken { marketKit.feeRanksSingle(it, currencyCode) }

    suspend fun holdersRanksSingle(currencyCode: String) =
        requestWithAuthToken { marketKit.holderRanksSingle(it, currencyCode) }

    // Overview

    suspend fun marketOverviewSingle(currencyCode: String) = marketKit.marketOverviewSingle(currencyCode)

    suspend fun marketGlobalSingle(currencyCode: String) = marketKit.marketGlobalSingle(currencyCode)

    suspend fun topPairsSingle(currencyCode: String, page: Int, limit: Int) = marketKit.topPairsSingle(currencyCode, page, limit)

    suspend fun topMoversSingle(currencyCode: String) = marketKit.topMoversSingle(currencyCode)

    suspend fun topCoinsMarketInfosSingle(top: Int, currencyCode: String) = marketKit.topCoinsMarketInfosSingle(top, currencyCode)

    // Chart Info

    suspend fun chartStartTimeSingle(coinUid: String) = marketKit.chartStartTimeSingle(coinUid)

    suspend fun chartPointsSingle(coinUid: String, currencyCode: String, periodType: HsPeriodType) =
        marketKit.chartPointsSingle(coinUid, currencyCode, periodType)

    suspend fun chartPointsSingle(coinUid: String, currencyCode: String, period: HsPointTimePeriod, pointCount: Int) =
        marketKit.chartPointsSingle(coinUid, currencyCode, period, pointCount)

    // Global Market Info

    suspend fun globalMarketPointsSingle(currencyCode: String, timePeriod: HsTimePeriod) =
        marketKit.globalMarketPointsSingle(currencyCode, timePeriod)

    suspend fun topPlatformsSingle(currencyCode: String) =
        marketKit.topPlatformsSingle(currencyCode)

    suspend fun topPlatformMarketCapStartTimeSingle(platform: String) =
        marketKit.topPlatformMarketCapStartTimeSingle(platform)

    suspend fun topPlatformMarketCapPointsSingle(
        chain: String,
        currencyCode: String,
        periodType: HsPeriodType
    ) = marketKit.topPlatformMarketCapPointsSingle(chain, currencyCode, periodType)

    suspend fun topPlatformCoinListSingle(chain: String, currencyCode: String) =
        marketKit.topPlatformMarketInfosSingle(chain, currencyCode)

    suspend fun getCoinSignalsSingle(coinUids: List<String>) = marketKit.coinsSignalsSingle(coinUids)

    // NFT

    suspend fun nftCollections(): List<NftTopCollection> =
        marketKit.nftTopCollections()

    suspend fun subscriptionsSingle(addresses: List<String>) =
        marketKit.subscriptionsSingle(addresses)

    suspend fun authGetSignMessage(address: String) =
        marketKit.authGetSignMessage(address)

    suspend fun authenticate(signature: String, address: String) =
        marketKit.authenticate(signature, address)

    // Misc

    fun syncInfo(): SyncInfo {
        return marketKit.syncInfo()
    }

    suspend fun requestPersonalSupport(username: String): Response<Void> =
        requestWithAuthToken { marketKit.requestPersonalSupport(it, username) }

    suspend fun requestVipSupport(subscriptionId: String): Map<String, String> =
        requestWithAuthToken { marketKit.requestVipSupport(it, subscriptionId) }

    suspend fun getStocks(currencyCode: String): List<Stock> = marketKit.getStocks(currencyCode)

    // Stats

    suspend fun sendStats(stats: String, appVersion: String, appId: String?): Unit {
        return marketKit.sendStats(stats, appVersion, appId)
    }

    // Etf

    suspend fun etfs(category: String, currencyCode: String) = marketKit.etfSingle(category, currencyCode)

    suspend fun etfPoints(category: String, currencyCode: String, period: String) = marketKit.etfPointSingle(category, currencyCode, period)

    // Vaults

    suspend fun vaults(currencyCode: String): List<Vault> {
        return requestWithAuthToken { marketKit.vaultsSingle(currencyCode) }
    }

    suspend fun vault(address: String, currencyCode: String, periodType: HsTimePeriod): Vault {
        return requestWithAuthToken { marketKit.vaultSingle(address, currencyCode, periodType) }
    }

    // Custom / Safe4 token storage helpers

    fun getTokenEntity(uids: List<String>, type: String): List<TokenEntity> =
        marketKit.getTokenEntity(uids, type)

    fun insertTokenEntity(tokenEntity: TokenEntity) =
        marketKit.insertTokenEntity(tokenEntity)

    fun removeTokenEntity(syncSourceId: String, address: String) =
        marketKit.removeTokenEntity(syncSourceId, address)

    fun insertCoin(coin: Coin) =
        marketKit.insertCoin(coin)

    fun deleteCoin(coinUid: String) =
        marketKit.deleteCoin(coinUid)

    fun ensureSafeFourUsdt() =
        marketKit.ensureSafeFourUsdt()

    fun ensureSafeFourDisplay() =
        marketKit.ensureSafeFourDisplay()

    fun deletePrice(coinUid: String) =
        marketKit.deleteCoinPrice(coinUid)

    /** Inject Safe4 SRC20 prices from /list/market/prices into MarketKit storage */
    fun saveCoinPrice(prices: List<CoinPrice>) =
        marketKit.saveCoinPrice(prices)

}
