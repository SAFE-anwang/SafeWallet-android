package io.horizontalsystems.bankwallet.modules.send.safe

import io.horizontalsystems.walletkit.core.AppLogger
import io.horizontalsystems.walletkit.modules.amount.AmountInputType
import io.horizontalsystems.bankwallet.entities.toWalletKit
import io.horizontalsystems.bankwallet.modules.send.SendModule
import io.horizontalsystems.bankwallet.modules.send.submodules.address.SendAddressModule
import io.horizontalsystems.bankwallet.modules.send.submodules.amount.SendAmountModule
import io.horizontalsystems.bankwallet.modules.send.submodules.fee.SendFeeModule
import io.horizontalsystems.bankwallet.modules.send.submodules.hodler.SendHodlerModule
import io.horizontalsystems.bankwallet.modules.send.submodules.memo.SendMemoModule
import io.horizontalsystems.hodler.HodlerData
import io.horizontalsystems.hodler.HodlerPlugin
import io.horizontalsystems.hodler.LockTimeInterval
import io.reactivex.Single
import java.math.BigDecimal

class SendSafeHandler(
        private val interactor: SendModule.ISendSafeInteractor)
    : SendModule.ISendHandler, SendModule.ISendSafeInteractorDelegate, SendAmountModule.IAmountModuleDelegate,
      SendAddressModule.IAddressModuleDelegate, SendFeeModule.IFeeModuleDelegate,
      SendHodlerModule.IHodlerModuleDelegate {

    private fun syncValidation() {
        var amountError: Throwable? = null
        var addressError: Throwable? = null

        try {
            amountModule?.validAmount()
        } catch (e: Exception) {
            amountError = e
        }

        try {
            addressModule?.validateAddress()
        } catch (e: Exception) {
            addressError = e
        }

        delegate.onChange(amountError == null && addressError == null && feeModule?.isValid == true, amountError, addressError)
    }

    private fun syncAvailableBalance() {
        interactor.fetchAvailableBalance(addressModule?.currentAddress?.hex)
    }

    private fun syncFee() {
        interactor.fetchFee(amountModule!!.coinAmount.value, addressModule!!.currentAddress?.hex)
    }

    private fun syncMinimumAmount() {
        interactor.fetchMinimumAmount(addressModule?.currentAddress?.hex)
            ?.let { amountModule?.setMinimumAmount(it) }
        syncValidation()
    }

    // SendModule.ISendHandler

    override var amountModule: SendAmountModule.IAmountModule? = null
    override var addressModule: SendAddressModule.IAddressModule? = null
    override var feeModule: SendFeeModule.IFeeModule? = null
    override var memoModule: SendMemoModule.IMemoModule? = null
    override var hodlerModule: SendHodlerModule.IHodlerModule? = null

    override lateinit var delegate: SendModule.ISendHandlerDelegate
    override fun sync() {}

    override val inputItems: List<SendModule.Input> =
        mutableListOf<SendModule.Input>().apply {
            add(SendModule.Input.Amount)
            add(SendModule.Input.Address())
            add(SendModule.Input.Fee)
            add(SendModule.Input.Hodler)
            add(SendModule.Input.ProceedButton)
        }

    override fun onModulesDidLoad() {
        syncAvailableBalance()
        syncMinimumAmount()
    }

    override fun confirmationViewItems(): List<SendModule.SendConfirmationViewItem> {
        val hodlerData = hodlerModule?.pluginData()?.get(HodlerPlugin.id) as? HodlerData
        val lockTimeInterval = hodlerData?.lockTimeInterval
        return mutableListOf<SendModule.SendConfirmationViewItem>().apply {
            add(SendModule.SendConfirmationAmountViewItem(
                amountModule!!.coinValue(),
                amountModule!!.currencyValue(),
                addressModule!!.validAddress().toWalletKit(),
                lockTimeInterval != null))

            add(SendModule.SendConfirmationFeeViewItem(feeModule!!.coinValue, feeModule!!.currencyValue))

            lockTimeInterval?.let {
                add(SendModule.SendConfirmationLockTimeViewItem(it))
            }
        }
    }

    override fun sendSingle(logger: AppLogger): Single<Unit> {
        val hodlerData = hodlerModule?.pluginData()
        if ( hodlerData != null && !hodlerData.isEmpty() ){
            val data = hodlerData !! [ HodlerPlugin.id ] as HodlerData
            return interactor.send(amountModule!!.validAmount(), addressModule!!.validAddress().hex, logger , data.lockTimeInterval, null)
        }
        return interactor.send(amountModule!!.validAmount(), addressModule!!.validAddress().hex, logger , null, null)
    }

    // SendModule.ISendBitcoinInteractorDelegate

    override fun didFetchAvailableBalance(availableBalance: BigDecimal) {
        amountModule?.setAvailableBalance(availableBalance)
        syncValidation()
    }

    override fun didFetchFee(fee: BigDecimal) {
        feeModule?.setFee(fee)
    }

    // SendAmountModule.ModuleDelegate

    override fun onChangeAmount() {
        syncFee()
        syncValidation()
    }

    override fun onChangeInputType(inputType: AmountInputType) {
        feeModule?.setInputType(inputType)
    }

    // SendAddressModule.ModuleDelegate

    override fun validate(address: String) {
        interactor.validate(address)
    }

    override fun onUpdateAddress() {
        syncAvailableBalance()
        syncFee()
        syncMinimumAmount()
    }

    override fun onUpdateAmount(amount: BigDecimal) {
        amountModule?.setAmount(amount)
    }

    // SendFeeModule.IFeeModuleDelegate

    override fun onUpdateFeeRate() {
    }

    override fun onUpdateLockTimeInterval(timeInterval: LockTimeInterval?) {
        syncAvailableBalance()
        syncFee()
        syncMinimumAmount()
    }

    override fun onUpdateLineLock(
        lockedValue: String?,
        startMonth: String?,
        intervalMonth: String?
    ) {

    }
}
