package io.horizontalsystems.bankwallet.modules.send

import io.horizontalsystems.hodler.LockTimeInterval
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.AppLogger
import io.horizontalsystems.walletkit.core.HSCaution
import io.horizontalsystems.walletkit.entities.Address
import io.horizontalsystems.walletkit.entities.CoinValue
import io.horizontalsystems.walletkit.entities.CurrencyValue
import io.horizontalsystems.bankwallet.modules.send.submodules.address.SendAddressModule
import io.horizontalsystems.bankwallet.modules.send.submodules.amount.SendAmountModule
import io.horizontalsystems.bankwallet.modules.send.submodules.fee.SendFeeModule
import io.horizontalsystems.bankwallet.modules.send.submodules.hodler.SendHodlerModule
import io.horizontalsystems.bankwallet.modules.send.submodules.memo.SendMemoModule
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.core.ISendSafeAdapter
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.bankwallet.modules.safe4.linelock.LineLockSendHandler
import io.horizontalsystems.bankwallet.modules.safe4.linelock.LineLockSendInteractor
import io.horizontalsystems.bankwallet.modules.safe4.safe2wsafe.SendSafeConvertHandler
import io.horizontalsystems.bankwallet.modules.safe4.safe2wsafe.SendSafeConvertInteractor
import io.horizontalsystems.bankwallet.modules.send.safe.SendSafeHandler
import io.horizontalsystems.bankwallet.modules.send.safe.SendSafeInteractor
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.reactivex.Single
import java.math.BigDecimal

private fun createSendPresenter(sendHandler: SendModule.ISendHandler): SendPresenter {
    val interactor = SendInteractor()
    val router = SendRouter()
    val view = SendView()
    val presenter = SendPresenter(interactor, router)

    presenter.view = view
    presenter.handler = sendHandler
    sendHandler.delegate = presenter
    interactor.delegate = presenter

    if (sendHandler is SendAmountModule.IAmountModuleDelegate) {
        presenter.amountModuleDelegate = sendHandler
    }
    if (sendHandler is SendAddressModule.IAddressModuleDelegate) {
        presenter.addressModuleDelegate = sendHandler
    }
    if (sendHandler is SendFeeModule.IFeeModuleDelegate) {
        presenter.feeModuleDelegate = sendHandler
    }
    if (sendHandler is SendHodlerModule.IHodlerModuleDelegate) {
        presenter.hodlerModuleDelegate = sendHandler
    }

    return presenter
}

/**
 * Safe legacy send flow contracts and amount helpers.
 *
 * Shared amount types also exist on [io.horizontalsystems.walletkit.modules.send.SendModule] for
 * walletkit send/EVM code; app Safe send UI uses this module for [Input] and [ISendHandler].
 */
object SendModule {

    typealias AmountData = io.horizontalsystems.walletkit.modules.send.SendModule.AmountData
    typealias AmountInfo = io.horizontalsystems.walletkit.modules.send.SendModule.AmountInfo

    interface IRouter {
        fun closeWithSuccess()
    }

    interface IView {
        var delegate: IViewDelegate

        fun loadInputItems(inputs: List<Input>)
        fun setSendButtonEnabled(actionState: SendPresenter.ActionState)
        fun showConfirmation(confirmationViewItems: List<SendConfirmationViewItem>)
        fun showErrorInToast(error: Throwable)
    }

    interface IViewDelegate {
        var view: IView
        val handler: ISendHandler

        fun onViewDidLoad()
        fun onModulesDidLoad()
        fun onProceedClicked()
        fun onSendConfirmed(logger: AppLogger)
        fun onClear()
    }

    interface ISendInteractor {
        var delegate: ISendInteractorDelegate

        fun send(sendSingle: Single<Unit>, logger: AppLogger)
        fun clear()
    }

    interface ISendInteractorDelegate {
        fun sync()
        fun didSend()
        fun didFailToSend(error: Throwable)
    }

    interface ISendHandler {
        var amountModule: SendAmountModule.IAmountModule?
        var addressModule: SendAddressModule.IAddressModule?
        var feeModule: SendFeeModule.IFeeModule?
        var memoModule: SendMemoModule.IMemoModule?
        var hodlerModule: SendHodlerModule.IHodlerModule?

        val inputItems: List<Input>
        var delegate: ISendHandlerDelegate

        fun sync()
        fun onModulesDidLoad()
        fun onClear() {}

        @Throws
        fun confirmationViewItems(): List<SendConfirmationViewItem>
        fun sendSingle(logger: AppLogger): Single<Unit>
    }

    interface ISendHandlerDelegate {
        fun onChange(isValid: Boolean, amountError: Throwable?, addressError: Throwable?)
    }

    sealed class Input {
        object Amount : Input()
        class Address(val editable: Boolean = false) : Input()
        object Fee : Input()
        class Memo(val maxLength: Int, val hidden: Boolean = false) : Input()
        object ProceedButton : Input()
        object Hodler : Input()
    }

    abstract class SendConfirmationViewItem

    data class SendConfirmationAmountViewItem(
        val coinValue: CoinValue,
        val currencyValue: CurrencyValue?,
        val receiver: Address,
        val locked: Boolean = false,
        val wsafeHex: String = ""
    ) : SendConfirmationViewItem()

    data class SendConfirmationFeeViewItem(
        val coinValue: CoinValue,
        val currencyValue: CurrencyValue?,
    ) : SendConfirmationViewItem()

    data class SendConfirmationTotalViewItem(
        val primaryInfo: AmountInfo,
        val secondaryInfo: AmountInfo?
    ) : SendConfirmationViewItem()

    data class SendConfirmationMemoViewItem(val memo: String?) : SendConfirmationViewItem()

    data class SendConfirmationLockTimeViewItem(val lockTimeInterval: LockTimeInterval) : SendConfirmationViewItem()

    interface ISendSafeInteractor {
        fun fetchAvailableBalance(address: String?)
        fun fetchMinimumAmount(address: String?): BigDecimal?
        fun fetchFee(amount: BigDecimal, address: String?)
        fun validate(address: String)
        fun send(amount: BigDecimal, address: String, logger: AppLogger, lockTimeInterval: LockTimeInterval?, reverseHex: String?): Single<Unit>
        fun clear()
    }

    interface ISendSafeInteractorDelegate {
        fun didFetchAvailableBalance(availableBalance: BigDecimal)
        fun didFetchFee(fee: BigDecimal)
    }

    class Factory(private val wallet: Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val safeAdapter = App.adapterManager.getAdapterForWallet<ISendSafeAdapter>(wallet) as ISendSafeAdapter
            val safeInteractor = SendSafeInteractor(safeAdapter)
            val sendHandler = SendSafeHandler(safeInteractor)
            return createSendPresenter(sendHandler) as T
        }
    }

    class Factory2(
        @Suppress("UNUSED_PARAMETER") safeAdapter: ISendSafeAdapter,
        private val sendHandler: ISendHandler,
        @Suppress("UNUSED_PARAMETER") safeInteractor: ISendSafeInteractor,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            createSendPresenter(sendHandler) as T
    }

    class SafeConvertFactory2(
        @Suppress("UNUSED_PARAMETER") safeAdapter: ISendSafeAdapter,
        private val sendHandler: ISendHandler,
        @Suppress("UNUSED_PARAMETER") safeInteractor: ISendSafeInteractor,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            createSendPresenter(sendHandler) as T
    }

    class LineLockFactory2(
        @Suppress("UNUSED_PARAMETER") safeAdapter: ISendSafeAdapter,
        private val sendHandler: ISendHandler,
        @Suppress("UNUSED_PARAMETER") safeInteractor: ISendSafeInteractor,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            createSendPresenter(sendHandler) as T
    }

    class LineLockFactory(private val wallet: Wallet) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val safeAdapter = App.adapterManager.getAdapterForWallet<ISendSafeAdapter>(wallet) as ISendSafeAdapter
            val safeInteractor = LineLockSendInteractor(safeAdapter)
            val sendHandler = LineLockSendHandler(safeInteractor)
            return createSendPresenter(sendHandler) as T
        }
    }

    class SafeConvertFactory(
        private val safeWallet: Wallet,
        private val ethAdapter: ISendEthereumAdapter,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val safeAdapter = App.adapterManager.getAdapterForWallet<ISendSafeAdapter>(safeWallet) as ISendSafeAdapter
            val wsafeAdapter = ethAdapter
            val safeInteractor = SendSafeConvertInteractor(safeAdapter)
            val sendHandler = SendSafeConvertHandler(safeInteractor, wsafeAdapter)
            return createSendPresenter(sendHandler) as T
        }
    }
}
