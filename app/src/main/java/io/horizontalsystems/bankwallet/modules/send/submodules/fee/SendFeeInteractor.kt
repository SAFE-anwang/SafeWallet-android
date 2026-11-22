package io.horizontalsystems.bankwallet.modules.send.submodules.fee

import io.horizontalsystems.walletkit.core.FeeRatePriority
import io.horizontalsystems.walletkit.core.IFeeRateProvider
import io.horizontalsystems.walletkit.core.isCustom
import io.horizontalsystems.walletkit.core.managers.MarketKitWrapper
import io.horizontalsystems.walletkit.entities.Currency
import io.horizontalsystems.marketkit.models.Token
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal

class SendFeeInteractor(
    private val baseCurrency: Currency,
    private val marketKit: MarketKitWrapper,
    private val feeRateProvider: IFeeRateProvider?,
    private val platformCoin: Token)
    : SendFeeModule.IInteractor {

    var delegate: SendFeeModule.IInteractorDelegate? = null
    private var rateJob: Job? = null

    init {
        if (!platformCoin.isCustom) {
            rateJob = GlobalScope.launch(Dispatchers.IO) {
                marketKit.coinPriceObservable("xrate-service", platformCoin.coin.uid, baseCurrency.code)
                    .collect { marketInfo ->
                        delegate?.didUpdateExchangeRate(marketInfo.value)
                    }
            }
        }
    }

    override val feeRatePriorityList: List<FeeRatePriority> =
        when (feeRateProvider) {
            null -> listOf()
            else -> listOf(FeeRatePriority.LOW, FeeRatePriority.RECOMMENDED, FeeRatePriority.HIGH)
        }

    override val defaultFeeRatePriority: FeeRatePriority? = FeeRatePriority.RECOMMENDED

    override fun getRate(coinUid: String): BigDecimal? {
        return marketKit.coinPrice(coinUid, baseCurrency.code)?.value
    }

    override fun syncFeeRate(feeRatePriority: FeeRatePriority) {
        if (feeRateProvider == null)
            return

        GlobalScope.launch {
            try {
                val feeRate = feeRateProvider.getFeeRates()
                withContext(Dispatchers.Main) {
                    delegate?.didUpdate(feeRate.recommended, feeRatePriority)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    delegate?.didReceiveError(e)
                }
            }
        }
    }

    override fun onClear() {
        rateJob?.cancel()
    }
}
