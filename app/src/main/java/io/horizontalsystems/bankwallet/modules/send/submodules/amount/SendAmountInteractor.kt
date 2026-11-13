package io.horizontalsystems.bankwallet.modules.send.submodules.amount

import io.horizontalsystems.walletkit.core.BackgroundManager
import io.horizontalsystems.walletkit.core.ILocalStorage
import io.horizontalsystems.walletkit.core.isCustom
import io.horizontalsystems.walletkit.core.managers.MarketKitWrapper
import io.horizontalsystems.walletkit.entities.Currency
import io.horizontalsystems.walletkit.modules.amount.AmountInputType
import io.horizontalsystems.bankwallet.modules.send.SendModule
import io.horizontalsystems.marketkit.models.Token
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.math.BigDecimal

class SendAmountInteractor(
    private val baseCurrency: Currency,
    private val marketKit: MarketKitWrapper,
    private val localStorage: ILocalStorage,
    private val token: Token,
    private val backgroundManager: BackgroundManager
) : SendAmountModule.IInteractor {

    private var rateJob: Job? = null
    var delegate: SendAmountModule.IInteractorDelegate? = null

    init {

        if (!token.isCustom) {
            rateJob = GlobalScope.launch(Dispatchers.IO) {
                marketKit.coinPriceObservable("xrate-service", token.coin.uid, baseCurrency.code)
                    .collect { marketInfo ->
                        delegate?.didUpdateRate(marketInfo.value)
                    }
            }
        }
    }

    override var defaultInputType: AmountInputType
        get() = localStorage.amountInputType ?: AmountInputType.COIN
        set(value) { localStorage.amountInputType = value }

    override fun getRate(): BigDecimal? {
        return marketKit.coinPrice(token.coin.uid, baseCurrency.code)?.value
    }


    override fun onCleared() {
        rateJob?.cancel()
    }

}
