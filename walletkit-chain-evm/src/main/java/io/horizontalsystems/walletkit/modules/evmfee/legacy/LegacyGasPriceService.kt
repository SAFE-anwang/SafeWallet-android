package io.horizontalsystems.walletkit.modules.evmfee.legacy

import android.util.Log
import io.horizontalsystems.walletkit.core.isCoroutineCancellation
import io.horizontalsystems.walletkit.entities.DataState
import io.horizontalsystems.walletkit.modules.evmfee.Bound
import io.horizontalsystems.walletkit.modules.evmfee.FeeSettingsWarning
import io.horizontalsystems.walletkit.modules.evmfee.GasPriceInfo
import io.horizontalsystems.walletkit.modules.evmfee.IEvmGasPriceService
import io.horizontalsystems.ethereumkit.core.LegacyGasPriceProvider
import io.horizontalsystems.ethereumkit.models.GasPrice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.math.BigDecimal
import kotlinx.coroutines.cancel
import kotlinx.coroutines.rx2.await
import kotlin.math.max

class LegacyGasPriceService(
    private val gasPriceProvider: LegacyGasPriceProvider,
    private val minRecommendedGasPrice: Long? = DEFAULT_GAS_PRICE,
    /**
     * Initial gasPrice shown before the node recommendation returns.
     *
     * Default 100_000_000 wei (0.1 Gwei): some chains (e.g. Safe4) return a very low
     * eth_gasPrice, and fetching the recommended value needs a network round-trip.
     * Start with 0.1 Gwei so the fee cell is not stuck on N/A; "Recommended" still
     * overwrites with the node value.
     */
    private val initialGasPrice: Long? = DEFAULT_GAS_PRICE,
) : IEvmGasPriceService() {
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var setGasPriceGeneration = 0
    private var recommendedGasPrice: Long? = null

    private val overpricingBound = Bound.Multiplied(BigDecimal(3))
    private val riskOfStuckBound = Bound.Multiplied(BigDecimal(0.9))

    private var state: DataState<GasPriceInfo> = DataState.Loading
    private var started = false

    override fun createState() = state

    init {
        start()
    }

    override fun clear() {
        setGasPriceGeneration++
        coroutineScope.cancel()
    }

    override fun start() {
        if (started) return
        started = true
        if (initialGasPrice != null) {
            setGasPrice(initialGasPrice)
        } else {
            setRecommended()
        }
    }

    private suspend fun getRecommendedGasPriceSingle(): Long {
        recommendedGasPrice?.let {
            return it
        }

        val gasPrice = gasPriceProvider.gasPriceSingle().await()
        val adjustedGasPrice = gasPrice.coerceAtLeast(minRecommendedGasPrice ?: 0)

        recommendedGasPrice = adjustedGasPrice

        return adjustedGasPrice
    }

    override fun setRecommended() {
        setGasPriceInternal(null)
    }

    fun setGasPrice(value: Long) {
        setGasPriceInternal(value)
    }

    private fun setGasPriceInternal(value: Long?) {
        val generation = ++setGasPriceGeneration
        coroutineScope.launch {
            try {
                val recommended = getRecommendedGasPriceSingle()

                val gasPriceInfo = if (value == null) {
                    GasPriceInfo(
                        gasPrice = GasPrice.Legacy(recommended),
                        gasPriceDefault = GasPrice.Legacy(recommended),
                        default = true,
                        warnings = listOf<FeeSettingsWarning>(),
                        errors = listOf()
                    )
                } else {
                    val warnings = buildList {
                        if (value < riskOfStuckBound.calculate(recommended)) {
                            add(FeeSettingsWarning.RiskOfGettingStuckLegacy)
                        }
                        // Overpricing threshold is the larger of 3x recommended and an absolute
                        // floor. Safe4's recommended gasPrice is tiny (app floor 0.1 Gwei), so a
                        // pure multiple (3x0.1=0.3 Gwei) would warn on every normal adjustment.
                        if (value >= max(overpricingBound.calculate(recommended), MIN_OVERPRICING_GAS_PRICE)) {
                            add(FeeSettingsWarning.Overpricing)
                        }
                    }

                    GasPriceInfo(
                        gasPrice = GasPrice.Legacy(value),
                        gasPriceDefault = GasPrice.Legacy(recommended),
                        default = false,
                        warnings = warnings,
                        errors = listOf()
                    )
                }

                if (generation != setGasPriceGeneration) return@launch
                state = DataState.Success(gasPriceInfo)
                emitState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (generation != setGasPriceGeneration) return@launch
                if (e.isCoroutineCancellation()) return@launch
                Log.w("LegacyGasPriceService", "failed to resolve gas price", e)
                // User already picked a price: keep it on screen when recommended lookup fails.
                if (value == null) {
                    state = DataState.Error(e)
                    emitState()
                }
            }
        }
    }

    companion object {
        /** Default gasPrice: 100_000_000 wei (0.1 Gwei), used as the initial display value. */
        const val DEFAULT_GAS_PRICE = 100_000_000L

        /**
         * Absolute floor for the "fee too high" warning: 5 Gwei.
         *
         * Safe4's recommended gasPrice is very low (app floor 0.1 Gwei); a multiple-only
         * threshold would flag every normal fee. Chains with higher recommendations still
         * use the multiple when it exceeds this floor.
         */
        const val MIN_OVERPRICING_GAS_PRICE = 5_000_000_000L
    }
}
