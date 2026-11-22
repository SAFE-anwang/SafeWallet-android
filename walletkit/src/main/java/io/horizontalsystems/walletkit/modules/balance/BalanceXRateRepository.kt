package io.horizontalsystems.walletkit.modules.balance

import io.horizontalsystems.walletkit.core.managers.CurrencyManager
import io.horizontalsystems.walletkit.core.managers.MarketKitWrapper
import io.horizontalsystems.marketkit.models.CoinPrice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

class BalanceXRateRepository(
    private val tag: String,
    private val currencyManager: CurrencyManager,
    private val marketKit: MarketKitWrapper
) {
    val baseCurrency by currencyManager::baseCurrency
    private var coinUids = listOf<String>()

    private val coroutineScope = CoroutineScope(Dispatchers.Default)
    private var latestRateJob: Job? = null
    private var baseCurrencyJob: Job? = null

    private val itemFlow = MutableSharedFlow<Map<String, CoinPrice?>>()
    val itemObservable: Flow<Map<String, CoinPrice?>> get() = itemFlow
        .onStart {
            subscribeForBaseCurrencyUpdate()
            subscribeForLatestRateUpdates()
        }
        .onCompletion {
            unsubscribeFromBaseCurrencyUpdate()
            unsubscribeFromLatestRateUpdates()
        }

    private fun subscribeForBaseCurrencyUpdate() {
        baseCurrencyJob?.cancel()
        baseCurrencyJob = coroutineScope.launch {
            currencyManager.baseCurrencyUpdatedFlow.collect {
                unsubscribeFromLatestRateUpdates()
                itemFlow.emit(getLatestRates())
                subscribeForLatestRateUpdates()
            }
        }
    }

    private fun unsubscribeFromBaseCurrencyUpdate() {
        baseCurrencyJob?.cancel()
    }

    fun setCoinUids(coinUids: List<String>) {
        unsubscribeFromLatestRateUpdates()
        this.coinUids = coinUids
        subscribeForLatestRateUpdates()
        // Push a full aliased snapshot immediately — observable only emits partial diffs
        coroutineScope.launch {
            itemFlow.emit(getLatestRates())
        }
    }

    fun getLatestRates(): Map<String, CoinPrice?> {
        return withSafe4Alias(
            coinUids.associateWith { null } + marketKit.coinPriceMap(coinUids, baseCurrency.code)
        )
    }

    fun refresh() {
        marketKit.refreshCoinPrices(baseCurrency.code)
    }

    private fun subscribeForLatestRateUpdates() {
        latestRateJob?.cancel()
        latestRateJob = coroutineScope.launch {
            marketKit.coinPriceMapObservable(tag, coinUids, baseCurrency.code).collect { partial ->
                // Merge partial scheduler updates into a full map and alias safe4-coin ← safe-coin
                val merged = coinUids.associateWith { null }.toMutableMap<String, CoinPrice?>()
                // Keep previously known prices from market kit (not only this emission)
                merged.putAll(marketKit.coinPriceMap(coinUids, baseCurrency.code))
                merged.putAll(partial)
                itemFlow.emit(withSafe4Alias(merged))
            }
        }
    }

    /** Native Safe4 uses the same Safe market feed as BEP20/ERC20 (safe-coin). */
    private fun withSafe4Alias(rates: Map<String, CoinPrice?>): Map<String, CoinPrice?> {
        if (!coinUids.contains("safe4-coin")) return rates
        if (rates["safe4-coin"] != null) return rates
        val safe = rates["safe-coin"]
            ?: marketKit.coinPrice("safe-coin", baseCurrency.code)
            ?: return rates
        return rates + ("safe4-coin" to safe.copy(coinUid = "safe4-coin"))
    }

    private fun unsubscribeFromLatestRateUpdates() {
        latestRateJob?.cancel()
    }
}