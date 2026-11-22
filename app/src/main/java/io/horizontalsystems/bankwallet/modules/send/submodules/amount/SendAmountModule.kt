package io.horizontalsystems.bankwallet.modules.send.submodules.amount

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.bankwallet.core.providers.maxDecimal
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.entities.CoinValue
import io.horizontalsystems.walletkit.entities.CurrencyValue
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.amount.AmountInputType
import io.horizontalsystems.bankwallet.modules.send.SendModule
import io.horizontalsystems.bankwallet.modules.send.SendModule.AmountInfo
import io.horizontalsystems.bankwallet.ui.extensions.AmountInputView
import java.math.BigDecimal
import kotlin.math.min

object SendAmountModule {

    interface IView {

        fun setLoading(loading: Boolean)
        fun setAmount(amount: String)
        fun setAvailableBalance(availableBalance: String)
        fun setHint(hint: String)
        fun setValidationError(error: ValidationError?)
        fun revertAmount(amount: String)
        fun setMaxButtonVisible(visible: Boolean)
        fun setInputFields(inputParams: AmountInputView.InputParams)
    }

    interface IViewDelegate {
        fun onViewDidLoad()
        fun onAmountChange(amountString: String)
        fun onSwitchClick()
        fun onMaxClick()
    }

    interface IInteractor {
        var defaultInputType: AmountInputType
        fun getRate(): BigDecimal?
        fun onCleared()
    }

    interface IInteractorDelegate {
        fun didUpdateRate(rate: BigDecimal)
        fun willEnterForeground()
    }

    interface IAmountModule {

        val xRate: BigDecimal?
        val sendAmountInfo: SendAmountInfo
        val currentAmount: BigDecimal
        val inputType: AmountInputType
        val coinAmount: CoinValue
        val fiatAmount: CurrencyValue?

        fun coinValue(): CoinValue

        fun getLockedCoinValue(lockedValue: BigDecimal): CoinValue

        @Throws
        fun currencyValue(): CurrencyValue?

        @Throws
        fun getLockedCurrencyValue(lockedValue: BigDecimal): CurrencyValue?

        @Throws
        fun secondaryAmountInfo(): AmountInfo?

        @Throws
        fun validAmount(): BigDecimal

        fun setLoading(loading: Boolean)
        fun setAmount(amount: BigDecimal)
        fun setAvailableBalance(availableBalance: BigDecimal)
        fun setMinimumAmount(minimumAmount: BigDecimal)
        fun setMaximumAmount(maximumAmount: BigDecimal?)
        fun setMinimumRequiredBalance(minimumRequiredBalance: BigDecimal)
    }

    interface IAmountModuleDelegate {
        fun onChangeAmount()
        fun onChangeInputType(inputType: AmountInputType)
        fun onRateUpdated(rate: BigDecimal?) {}
    }

    open class ValidationError : Exception() {
        class EmptyValue(val field: String) : ValidationError()
        class InsufficientBalance(val availableBalance: AmountInfo?) : ValidationError()
        class NotEnoughForMinimumRequiredBalance(val minimumRequiredBalance: CoinValue) : ValidationError()
        class TooFewAmount(val minimumAmount: AmountInfo?) : ValidationError()
        class MaxAmountLimit(val maximumAmount: AmountInfo?) : ValidationError()
    }

    class Factory(private val wallet: Wallet,
                  private val sendHandler: SendModule.ISendHandler) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {

            val view = SendAmountView()
            val coinDecimal = min(wallet.decimal, App.appConfigProvider.maxDecimal)
            val currencyDecimal = App.appConfigProvider.fiatDecimal
            val baseCurrency = App.currencyManager.baseCurrency

            val interactor = SendAmountInteractor(baseCurrency, App.marketKit, App.localStorage, wallet.token, App.backgroundManager)
            val sendAmountPresenterHelper =
                    SendAmountPresenterHelper(App.numberFormatter, wallet.token, baseCurrency, coinDecimal,
                            currencyDecimal)
            val presenter = SendAmountPresenter(view, interactor, sendAmountPresenterHelper, wallet.token, baseCurrency)

            sendHandler.amountModule = presenter
            interactor.delegate = presenter

            return presenter as T
        }
    }

}

sealed class SendAmountInfo {
    object Max : SendAmountInfo()
    class Entered(val amount: BigDecimal) : SendAmountInfo()
    object NotEntered : SendAmountInfo()
}
