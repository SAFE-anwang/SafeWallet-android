package io.horizontalsystems.bankwallet.modules.swap.liquidity.send

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.*
import io.horizontalsystems.walletkit.core.ethereum.CautionViewItem
import io.horizontalsystems.walletkit.core.ethereum.CautionViewItemFactory
import io.horizontalsystems.walletkit.core.ethereum.EvmCoinServiceFactory
import io.horizontalsystems.walletkit.core.managers.CurrencyManager
import io.horizontalsystems.walletkit.core.managers.EvmKitWrapper
import io.horizontalsystems.walletkit.core.managers.MarketKitWrapper
import io.horizontalsystems.walletkit.core.providers.Translator
import io.horizontalsystems.walletkit.core.stats.StatSection
import io.horizontalsystems.walletkit.entities.CoinValue
import io.horizontalsystems.walletkit.entities.CurrencyValue
import io.horizontalsystems.bankwallet.entities.ViewState
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.balance.BalanceAdapterRepository
import io.horizontalsystems.walletkit.modules.balance.BalanceCache
import io.horizontalsystems.walletkit.modules.contacts.ContactsRepository
import io.horizontalsystems.walletkit.modules.contacts.model.Contact
import io.horizontalsystems.walletkit.modules.fee.FeeItem
import io.horizontalsystems.bankwallet.modules.send.SendModule
import io.horizontalsystems.walletkit.modules.send.SendModule.AmountInfo.CoinValueInfo
import io.horizontalsystems.walletkit.modules.send.SendModule.AmountInfo.CurrencyValueInfo
import io.horizontalsystems.bankwallet.modules.send.evm.SendEvmData
import io.horizontalsystems.bankwallet.modules.sendevmtransaction.ISendEvmTransactionService
import io.horizontalsystems.bankwallet.modules.sendevmtransaction.SendEvmTransactionService
import io.horizontalsystems.walletkit.modules.sendevmtransaction.AmountValues
import io.horizontalsystems.walletkit.modules.sendevmtransaction.SectionViewItem
import io.horizontalsystems.walletkit.modules.sendevmtransaction.ValueType
import io.horizontalsystems.walletkit.modules.sendevmtransaction.ViewItem
import io.horizontalsystems.bankwallet.modules.send.evm.EvmPriceImpactLevel
import io.horizontalsystems.walletkit.modules.swap.liquidity.util.Connect
import io.horizontalsystems.erc20kit.decorations.ApproveEip20Decoration
import io.horizontalsystems.erc20kit.decorations.OutgoingEip20Decoration
import io.horizontalsystems.ethereumkit.decorations.OutgoingDecoration
import io.horizontalsystems.ethereumkit.decorations.TransactionDecoration
import io.horizontalsystems.ethereumkit.models.Address
import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.ethereumkit.models.TransactionData
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.nftkit.decorations.OutgoingEip1155Decoration
import io.horizontalsystems.nftkit.decorations.OutgoingEip721Decoration
import io.horizontalsystems.oneinchkit.decorations.OneInchDecoration
import io.horizontalsystems.oneinchkit.decorations.OneInchSwapDecoration
import io.horizontalsystems.oneinchkit.decorations.OneInchUnoswapDecoration
import io.horizontalsystems.uniswapkit.decorations.SwapDecoration
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameter
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.tx.gas.DefaultGasProvider
import org.web3j.utils.Convert
import java.math.BigDecimal
import java.math.BigInteger

class AddLiquidityTransactionViewModel(
    val service: ISendEvmTransactionService,
    private val coinServiceFactory: EvmCoinServiceFactory,
    private val cautionViewItemFactory: CautionViewItemFactory,
    private val contactsRepo: ContactsRepository,
    private val blockchainType: BlockchainType,
    private val currencyManager: CurrencyManager,
    private val marketKit: MarketKitWrapper,
    private val chainToken: Token
) : ViewModel() {
    private val disposable = CompositeDisposable()

    val sendEnabledLiveData = MutableLiveData(false)

    val sendingLiveData = MutableLiveData<Unit>()
    val sendSuccessLiveData = MutableLiveData<ByteArray>()
    val sendFailedLiveData = MutableLiveData<String>()
    val cautionsLiveData = MutableLiveData<List<CautionViewItem>>()

    val viewItemsLiveData = MutableLiveData<List<SectionViewItem>>()

    val feeLiveData = MutableLiveData<FeeItem?>()
    val feeViewStateLiveData = MutableLiveData<ViewState>()

    init {
        service.stateObservable.subscribeIO { sync(it) }.let { disposable.add(it) }
        service.sendStateObservable.subscribeIO { sync(it) }.let { disposable.add(it) }
        sync(service.state)
        sync(service.sendState)

        viewModelScope.launch {
            contactsRepo.contactsFlow.collect {
                sync(service.state)
            }
        }
        viewModelScope.launch {
            service.start()
        }
        getFee()
    }

    val rate: CurrencyValue?
        get() {
            val baseCurrency = currencyManager.baseCurrency
            return marketKit.coinPrice(chainToken.coin.uid, baseCurrency.code)?.let {
                CurrencyValue(baseCurrency, it.value)
            }
        }

    private fun getFee() {
        GlobalScope.launch {
            try {
                val chain = when(chainToken.blockchainType) {
                    is BlockchainType.Ethereum -> Chain.Ethereum
                    is BlockchainType.BinanceSmartChain -> Chain.BinanceSmartChain
                    is BlockchainType.SafeFour -> Chain.SafeFour
                    else -> Chain.Ethereum
                }
                val web3j: Web3j = Connect.connect(chain)
                val gasPrice: BigInteger = web3j.ethGasPrice()
                    .send()
                    .getGasPrice()
                val gasLimit: BigInteger = BigInteger("50000")
                val transactionFee = gasPrice.multiply(gasLimit)
                val balanceResponse = web3j.ethGetBalance(service.ownAddress.hex, DefaultBlockParameterName.LATEST).send()
                val balance = balanceResponse.balance
                Log.d("getFee", "gasPrice=$gasPrice, transactionFee=${transactionFee}, walletBalance=${balance}")

                val feeAmountData = amountData(transactionFee, true)
                Log.e("getFee", "getFee=$transactionFee, ${feeAmountData.primary}, ${feeAmountData.secondary}")
                withContext(Dispatchers.Main) {
                    val feeViewItem = FeeItem(
                        primary = feeAmountData.primary.getFormattedPlain(),
                        secondary = feeAmountData.secondary?.getFormattedPlain()
                    )
                    feeLiveData.postValue(feeViewItem)
                    if (balance > transactionFee) {
                        sendEnabledLiveData.value = true
                    }
                }
            } catch (e: Exception) {
                cautionsLiveData.postValue(cautionViewItemFactory.cautionViewItems(listOf(), listOf(e)))
            }
        }
    }

    fun send(logger: AppLogger) {
        service.send(logger)
    }

    fun addLiquidity(logger: AppLogger) {
        service.addLiqudity(logger)
    }

    override fun onCleared() {
        disposable.clear()
    }

    @Synchronized
    private fun sync(state: SendEvmTransactionService.State) {
        /*when (state) {
            is SendEvmTransactionService.State.Ready -> {
                val sendEnabled = service.txDataState.additionalInfo?.uniswapInfo?.priceImpact?.level != EvmPriceImpactLevel.Forbidden
                sendEnabledLiveData.postValue(sendEnabled)
                cautionsLiveData.postValue(cautionViewItemFactory.cautionViewItems(state.warnings, errors = listOf()))
            }
            is SendEvmTransactionService.State.NotReady -> {
                sendEnabledLiveData.postValue(false)
                cautionsLiveData.postValue(cautionViewItemFactory.cautionViewItems(state.warnings, state.errors))
            }
        }*/

        viewItemsLiveData.postValue(getItems(service.txDataState))
    }

    private fun getItems(dataState: SendEvmTransactionService.TxDataState): List<SectionViewItem> {
        val additionalInfo = dataState.additionalInfo

        if (dataState.decoration != null) {
            val sections = getViewItems(dataState.decoration, additionalInfo)
            if (sections != null) return sections
        }

        if (additionalInfo != null) {
            /*val oneInchSwapInfo = additionalInfo.oneInchSwapInfo
            if (oneInchSwapInfo != null) {
                return getOneInchViewItems(oneInchSwapInfo)
            }*/
        }

        if (dataState.transactionData != null) {
            return getUnknownMethodItems(
                dataState.transactionData,
                service.methodName(dataState.transactionData.input),
                additionalInfo?.walletConnectInfo?.dAppName
            )
        }

        return listOf()
    }

    private fun sync(sendState: SendEvmTransactionService.SendState) =
        when (sendState) {
            SendEvmTransactionService.SendState.Idle -> Unit
            SendEvmTransactionService.SendState.Sending -> {
                sendEnabledLiveData.postValue(false)
                sendingLiveData.postValue(Unit)
            }
            is SendEvmTransactionService.SendState.Sent -> sendSuccessLiveData.postValue(sendState.transactionHash)
            is SendEvmTransactionService.SendState.Failed -> if (sendState.error.isCoroutineCancellation()) {
                Unit
            } else {
                sendFailedLiveData.postValue(convertError(sendState.error))
            }
        }

    private fun getViewItems(
        decoration: TransactionDecoration,
        additionalInfo: SendEvmData.AdditionalInfo?
    ): List<SectionViewItem>? =
        when (decoration) {
            is OutgoingDecoration -> getSendBaseCoinItems(
                decoration.to,
                decoration.value
            )

            is OutgoingEip20Decoration -> getEip20TransferViewItems(
                decoration.to,
                decoration.value,
                decoration.contractAddress
            )

            is ApproveEip20Decoration -> getEip20ApproveViewItems(
                decoration.spender,
                decoration.value,
                decoration.contractAddress
            )

            is SwapDecoration -> getUniswapViewItems(
                decoration.amountIn,
                decoration.amountOut,
                decoration.tokenIn,
                decoration.tokenOut,
                decoration.recipient,
                additionalInfo?.uniswapInfo
            )

            /*is OneInchSwapDecoration -> getOneInchSwapViewItems(
                decoration.tokenIn,
                decoration.tokenOut,
                decoration.amountIn,
                decoration.amountOut,
                decoration.recipient,
                additionalInfo?.oneInchSwapInfo
            )

            is OneInchUnoswapDecoration -> getOneInchSwapViewItems(
                decoration.tokenIn,
                decoration.tokenOut,
                decoration.amountIn,
                decoration.amountOut,
                oneInchInfo = additionalInfo?.oneInchSwapInfo
            )

            is OneInchDecoration -> additionalInfo?.oneInchSwapInfo?.let { getOneInchViewItems(it) }*/

            is OutgoingEip721Decoration -> getNftTransferItems(
                decoration.to,
                BigInteger.ONE,
                additionalInfo?.sendInfo,
                decoration.tokenId,
            )

            is OutgoingEip1155Decoration -> getNftTransferItems(
                decoration.to,
                decoration.value,
                additionalInfo?.sendInfo,
                decoration.tokenId,
            )

            else -> null
        }

    private fun getNftTransferItems(
        recipient: Address,
        value: BigInteger,
        sendInfo: SendEvmData.SendInfo?,
        tokenId: BigInteger
    ): List<SectionViewItem> {

        val sections = mutableListOf<SectionViewItem>()
        val addressValue = recipient.eip55

        val viewItems = buildList {
            add(
                ViewItem.Subhead(
                    Translator.getString(R.string.Send_Confirmation_YouSend),
                    sendInfo?.nftShortMeta?.nftName ?: tokenId.toString(),
                    R.drawable.ic_arrow_up_right_12
                )
            )

            add(
                getNftAmount(
                    value,
                    sendInfo?.nftShortMeta?.previewImageUrl
                )
            )

            val contact = getContact(addressValue)

            add(
                ViewItem.Address(
                    Translator.getString(R.string.Send_Confirmation_To),
                    addressValue,
                    contact?.addresses?.first()?.address
                )
            )

            /*contact?.let {
                add(
                    ViewItem.ContactItem(it)
                )
            }*/
        }

        sections.add(SectionViewItem(viewItems))

        return sections
    }

    private fun getUniswapViewItems(
        amountIn: SwapDecoration.Amount,
        amountOut: SwapDecoration.Amount,
        tokenIn: SwapDecoration.Token,
        tokenOut: SwapDecoration.Token,
        recipient: Address?,
        uniswapInfo: SendEvmData.UniswapInfo?
    ): List<SectionViewItem>? {

        val coinServiceIn = getCoinService(tokenIn) ?: return null
        val coinServiceOut = getCoinService(tokenOut) ?: return null

        val sections = mutableListOf<SectionViewItem>()
        val inViewItems = mutableListOf<ViewItem>()
        val outViewItems = mutableListOf<ViewItem>()
        val otherViewItems = mutableListOf<ViewItem>()

        uniswapInfo?.slippage?.let {
            otherViewItems.add(
                ViewItem.Value(
                    Translator.getString(R.string.SwapSettings_SlippageTitle),
                    it,
                    ValueType.Regular
                )
            )
        }
        uniswapInfo?.deadline?.let {
            otherViewItems.add(
                ViewItem.Value(
                    Translator.getString(R.string.SwapSettings_DeadlineTitle),
                    it,
                    ValueType.Regular
                )
            )
        }
        if (recipient != null) {
            val addressValue = recipient.eip55
            val contact = getContact(addressValue)
            otherViewItems.add(
                ViewItem.Address(
                    Translator.getString(R.string.SwapSettings_RecipientAddressTitle),
                    addressValue,
                    contact?.addresses?.first()?.address
                )
            )
            /*contact?.let {
                otherViewItems.add(
                    ViewItem.ContactItem(it)
                )
            }*/
        }
        uniswapInfo?.price?.let {
            otherViewItems.add(
                ViewItem.Value(
                    Translator.getString(R.string.Swap_Price),
                    it,
                    ValueType.Regular
                )
            )
        }
        uniswapInfo?.priceImpact?.let {
            val type = when (it.level) {
                EvmPriceImpactLevel.Normal -> ValueType.Warning
                EvmPriceImpactLevel.Warning,
                EvmPriceImpactLevel.Forbidden -> ValueType.Forbidden
                else -> ValueType.Regular
            }

            otherViewItems.add(
                ViewItem.Value(
                    Translator.getString(R.string.Swap_PriceImpact),
                    it.value,
                    type
                )
            )
        }

        when (amountIn) {
            is SwapDecoration.Amount.Exact -> { // you pay exact
                val amountData = coinServiceIn.amountData(amountIn.value)
                inViewItems.add(getAmount(amountData, ValueType.Outgoing, coinServiceIn.token))
            }

            is SwapDecoration.Amount.Extremum -> { // you pay estimated
                val maxAmountData = coinServiceIn.amountData(amountIn.value)
                if (uniswapInfo?.estimatedIn != null) {
                    val estimatedAmount = getEstimatedSwapAmount(coinServiceIn.amountData(uniswapInfo.estimatedIn))
                    inViewItems.add(
                        ViewItem.Amount(
                            estimatedAmount.fiatAmount,
                            estimatedAmount.coinAmount,
                            ValueType.Outgoing,
                            coinServiceIn.token
                        )
                    )
                    /*otherViewItems.add(
                        ViewItem.ValueMulti(
                            Translator.getString(R.string.SwapInfo_MaxSpendTitle),
                            maxAmountData.primary.getFormatted(),
                            maxAmountData.secondary?.getFormatted() ?: "---",
                            ValueType.Regular
                        )
                    )*/

                } else {
                    inViewItems.add(getMaxAmount(maxAmountData, coinServiceIn.token))
                }
            }
        }

        when (amountOut) {
            is SwapDecoration.Amount.Exact -> { // you get exact
                val amountData = coinServiceOut.amountData(amountOut.value)
                outViewItems.add(
                    getAmount(amountData, ValueType.Incoming, coinServiceOut.token)
                )
            }

            is SwapDecoration.Amount.Extremum -> { // you get estimated
                val guaranteedAmountData = coinServiceOut.amountData(amountOut.value)
                if (uniswapInfo?.estimatedOut != null) {
                    getEstimatedSwapAmount(coinServiceOut.amountData(uniswapInfo.estimatedOut)).let {
                        outViewItems.add(
                            ViewItem.Amount(
                                it.fiatAmount,
                                it.coinAmount,
                                ValueType.Incoming,
                                coinServiceOut.token
                            )
                        )
                    }
                    /*otherViewItems.add(
                        ViewItem.ValueMulti(
                            Translator.getString(R.string.SwapInfo_GuaranteedAmountTitle),
                            guaranteedAmountData.primary.getFormatted(),
                            guaranteedAmountData.secondary?.getFormatted() ?: "---",
                            ValueType.Regular
                        )
                    )*/
                } else {
                    outViewItems.add(getGuaranteedAmount(guaranteedAmountData, coinServiceOut.token))
                }
            }
        }

        inViewItems.add(
            0, ViewItem.Subhead(
                Translator.getString(R.string.Swap_FromAmountTitle),
                coinServiceIn.token.coin.name,
                R.drawable.ic_arrow_up_right_12
            )
        )
        sections.add(SectionViewItem(inViewItems))

        outViewItems.add(
            0, ViewItem.Subhead(
                Translator.getString(R.string.Swap_ToAmountTitle),
                coinServiceOut.token.coin.name,
                R.drawable.ic_arrow_down_left_12
            )
        )
        sections.add(SectionViewItem(outViewItems))

        if (otherViewItems.isNotEmpty()) {
            sections.add(SectionViewItem(otherViewItems))
        }

        return sections
    }

    /*private fun getOneInchSwapViewItems(
        tokenIn: OneInchDecoration.Token,
        tokenOut: OneInchDecoration.Token?,
        amountIn: BigInteger,
        amountOut: OneInchDecoration.Amount,
        recipient: Address? = null,
        oneInchInfo: SendEvmData.OneInchSwapInfo?
    ): List<SectionViewItem>? {
        val coinServiceIn = getCoinService(tokenIn) ?: return null
        val coinServiceOut = tokenOut?.let { getCoinService(it) } ?: oneInchInfo?.tokenTo?.let { getCoinService(it) } ?: return null

        val sections = mutableListOf<SectionViewItem>()

        sections.add(
            SectionViewItem(
                listOf(
                    ViewItem.Subhead(
                        Translator.getString(R.string.Swap_FromAmountTitle),
                        coinServiceIn.token.coin.name,
                        R.drawable.ic_arrow_up_right_12
                    ),
                    getAmount(
                        coinServiceIn.amountData(amountIn),
                        ValueType.Outgoing,
                        coinServiceIn.token
                    )
                )
            )
        )

        val outViewItems: MutableList<ViewItem> = mutableListOf(
            ViewItem.Subhead(
                Translator.getString(R.string.Swap_ToAmountTitle),
                coinServiceOut.token.coin.name,
                R.drawable.ic_arrow_down_left_12
            )
        )

        var guaranteed: ViewItem? = null
        if (amountOut is OneInchDecoration.Amount.Extremum) {
            val guaranteedAmountData = coinServiceOut.amountData(amountOut.value)

            if (oneInchInfo?.estimatedAmountTo != null) {
                getEstimatedSwapAmount(coinServiceOut.amountData(oneInchInfo.estimatedAmountTo)).let {
                    outViewItems.add(
                        ViewItem.Amount(
                            it.fiatAmount,
                            it.coinAmount,
                            ValueType.Incoming,
                            coinServiceOut.token
                        )
                    )
                }
                guaranteed = ViewItem.ValueMulti(
                    Translator.getString(R.string.SwapInfo_GuaranteedAmountTitle),
                    guaranteedAmountData.primary.getFormatted(),
                    guaranteedAmountData.secondary?.getFormatted() ?: "---",
                    ValueType.Regular
                )
            } else {
                outViewItems.add(getGuaranteedAmount(guaranteedAmountData, coinServiceOut.token))
            }
        }
        sections.add(SectionViewItem(outViewItems))

        val additionalViewItems = mutableListOf<ViewItem>()
        oneInchInfo?.let { additionalViewItems.addAll(additionalViewItems(it, recipient)) }
        guaranteed?.let { additionalViewItems.add(it) }
        if (additionalViewItems.isNotEmpty()) {
            sections.add(SectionViewItem(additionalViewItems))
        }

        return sections
    }

    private fun additionalViewItems(oneInchSwapInfo: SendEvmData.OneInchSwapInfo, recipient: Address?): List<ViewItem> {
        val viewItems = mutableListOf<ViewItem>()
        oneInchSwapInfo.price?.let {
            viewItems.add(
                ViewItem.Value(
                    Translator.getString(R.string.Swap_Price),
                    it,
                    ValueType.Regular
                )
            )
        }
        getFormattedSlippage(oneInchSwapInfo.slippage)?.let { formattedSlippage ->
            viewItems.add(
                ViewItem.Value(
                    Translator.getString(R.string.SwapSettings_SlippageTitle),
                    formattedSlippage,
                    ValueType.Regular
                )
            )
        }

        if (recipient != null) {
            val addressValue = recipient.eip55
            val contact = getContact(addressValue)
            viewItems.add(
                ViewItem.Address(
                    Translator.getString(R.string.SwapSettings_RecipientAddressTitle),
                    addressValue,
                    contact == null,
                    blockchainType,
                    StatSection.AddressRecipient
                )
            )
            contact?.let {
                viewItems.add(
                    ViewItem.ContactItem(it)
                )
            }
        }
        return viewItems
    }

    private fun getOneInchViewItems(
        oneInchSwapInfo: SendEvmData.OneInchSwapInfo
    ): List<SectionViewItem> {
        val coinServiceIn = getCoinService(oneInchSwapInfo.tokenFrom)
        val coinServiceOut = getCoinService(oneInchSwapInfo.tokenTo)

        val sections = mutableListOf<SectionViewItem>()

        sections.add(
            SectionViewItem(
                listOf(
                    ViewItem.Subhead(
                        Translator.getString(R.string.Swap_FromAmountTitle),
                        coinServiceIn.token.coin.name,
                        R.drawable.ic_arrow_up_right_12
                    ),
                    getAmount(
                        coinServiceIn.amountData(oneInchSwapInfo.amountFrom),
                        ValueType.Outgoing,
                        coinServiceIn.token
                    )
                )
            )
        )

        val estimated = getEstimatedSwapAmount(coinServiceOut.amountData(oneInchSwapInfo.estimatedAmountTo)).let {
            ViewItem.Amount(it.fiatAmount, it.coinAmount, ValueType.Incoming, coinServiceOut.token)
        }

        sections.add(
            SectionViewItem(
                listOf(
                    ViewItem.Subhead(
                        Translator.getString(R.string.Swap_ToAmountTitle),
                        coinServiceOut.token.coin.name,
                        R.drawable.ic_arrow_down_left_12
                    ),
                    estimated
                )
            )
        )

        val amountOutMin = oneInchSwapInfo.estimatedAmountTo - oneInchSwapInfo.estimatedAmountTo / BigDecimal("100") * oneInchSwapInfo.slippage
        val guaranteedAmountData = coinServiceOut.amountData(amountOutMin.scaleUp(oneInchSwapInfo.tokenTo.decimals))

        val guaranteed = ViewItem.ValueMulti(
            Translator.getString(R.string.SwapInfo_GuaranteedAmountTitle),
            guaranteedAmountData.primary.getFormatted(),
            guaranteedAmountData.secondary?.getFormatted() ?: "n/a",
            ValueType.Regular
        )

        val recipient = try {
            oneInchSwapInfo.recipient?.let { Address(it.hex) }
        } catch (exception: Exception) {
            null
        }

        val additionalViewItems = additionalViewItems(oneInchSwapInfo, recipient) + guaranteed
        sections.add(SectionViewItem(additionalViewItems))

        return sections
    }

    private fun getFormattedSlippage(slippage: BigDecimal): String? {
        return if (slippage.compareTo(OneInchSwapSettingsModule.defaultSlippage) == 0) {
            null
        } else {
            "$slippage%"
        }
    }*/

    private fun getEip20TransferViewItems(
        to: Address,
        value: BigInteger,
        contractAddress: Address
    ): List<SectionViewItem>? {
        val coinService = coinServiceFactory.getCoinService(contractAddress) ?: return null

        val viewItems = mutableListOf(
            ViewItem.Subhead(
                Translator.getString(R.string.Send_Confirmation_YouSend),
                coinService.token.coin.name,
                R.drawable.ic_arrow_up_right_12
            ),
            getAmount(
                coinService.amountData(value),
                ValueType.Outgoing,
                coinService.token
            )
        )
        val addressValue = to.eip55
        val contact = getContact(addressValue)
        viewItems.add(
            ViewItem.Address(
                Translator.getString(R.string.Send_Confirmation_To),
                addressValue,
                contact?.addresses?.first()?.address
            )
        )
        /*contact?.let {
            viewItems.add(
                ViewItem.ContactItem(it)
            )
        }*/

        return listOf(SectionViewItem(viewItems))
    }

    private fun getContact(addressValue: String): Contact? {
        return contactsRepo.getContactsFiltered(blockchainType, addressQuery = addressValue).firstOrNull()
    }

    private fun getEip20ApproveViewItems(
        spender: Address,
        value: BigInteger,
        contractAddress: Address
    ): List<SectionViewItem>? {
        val coinService = coinServiceFactory.getCoinService(contractAddress) ?: return null

        val viewItems = buildList {
            if (value.compareTo(BigInteger.ZERO) == 0) {
                add(
                    ViewItem.Subhead(
                        Translator.getString(R.string.Approve_YouRevoke),
                        coinService.token.coin.name,
                    )
                )
                add(ViewItem.TokenItem(coinService.token))
            } else {
                add(
                    ViewItem.Subhead(
                        Translator.getString(R.string.Approve_YouApprove),
                        coinService.token.coin.name,
                    )
                )
                add(
                    getAmount(
                        coinService.amountData(value),
                        ValueType.Regular,
                        coinService.token
                    )
                )
            }

            val addressValue = spender.eip55
            val contact = getContact(addressValue)
            add(
                ViewItem.Address(
                    Translator.getString(R.string.Approve_Spender),
                    addressValue,
                    contact?.addresses?.first()?.address
                )
            )
            /*contact?.let {
                add(
                    ViewItem.ContactItem(it)
                )
            }*/
        }

        return listOf(SectionViewItem(viewItems))
    }

    private fun getUnknownMethodItems(
        transactionData: TransactionData,
        methodName: String?,
        dAppName: String?
    ): List<SectionViewItem> {
        val viewItems = buildList {
            add(
                getAmount(
                    coinServiceFactory.baseCoinService.amountData(transactionData.value),
                    ValueType.Outgoing,
                    coinServiceFactory.baseCoinService.token
                )
            )
            val toValue = transactionData.to.eip55
            val contact = getContact(toValue)
            add(
                ViewItem.Address(
                    Translator.getString(R.string.Send_Confirmation_To),
                    toValue,
                    contact?.addresses?.first()?.address
                )
            )
            /*contact?.let {
                add(
                    ViewItem.ContactItem(it)
                )
            }*/

            methodName?.let {
                add(
                    ViewItem.Value(
                        Translator.getString(R.string.Send_Confirmation_Method),
                        it,
                        ValueType.Regular
                    )
                )
            }

//            add(ViewItem.Input(transactionData.input.toHexString()))

            dAppName?.let {
                add(
                    ViewItem.Value(
                        Translator.getString(R.string.WalletConnect_SignMessageRequest_dApp),
                        it,
                        ValueType.Regular
                    )
                )
            }
        }

        return listOf(SectionViewItem(viewItems))
    }

    private fun getSendBaseCoinItems(to: Address, value: BigInteger): List<SectionViewItem> {
        val toValue = to.eip55
        val baseCoinService = coinServiceFactory.baseCoinService

        val viewItems = buildList {
            add(
                ViewItem.Subhead(
                    Translator.getString(R.string.Send_Confirmation_YouSend),
                    baseCoinService.token.coin.name,
                    R.drawable.ic_arrow_up_right_12
                )
            )
            add(
                getAmount(
                    baseCoinService.amountData(value),
                    ValueType.Outgoing,
                    baseCoinService.token
                )
            )
            val contact = getContact(toValue)
            add(
                ViewItem.Address(
                    Translator.getString(R.string.Send_Confirmation_To),
                    toValue,
                    contact?.addresses?.first()?.address
                )
            )
            /*contact?.let {
                add(
                    ViewItem.ContactItem(it)
                )
            }*/
        }

        return listOf(
            SectionViewItem(
                viewItems
            )
        )
    }

    private fun getCoinService(token: SwapDecoration.Token) = when (token) {
        SwapDecoration.Token.EvmCoin -> coinServiceFactory.baseCoinService
        is SwapDecoration.Token.Eip20Coin -> coinServiceFactory.getCoinService(token.address)
    }

    private fun getCoinService(token: OneInchDecoration.Token) = when (token) {
        OneInchDecoration.Token.EvmCoin -> coinServiceFactory.baseCoinService
        is OneInchDecoration.Token.Eip20Coin -> coinServiceFactory.getCoinService(token.address)
    }

    private fun getCoinService(token: Token) =
        coinServiceFactory.getCoinService(token)

    private fun getNftAmount(value: BigInteger, previewImageUrl: String?): ViewItem.NftAmount =
        ViewItem.NftAmount(previewImageUrl, "$value NFT", ValueType.Regular)

    private fun getAmount(amountData: SendModule.AmountData, valueType: ValueType, token: Token) =
        ViewItem.Amount(
            amountData.secondary?.getFormatted(),
            amountData.primary.getFormatted(),
            valueType,
            token
        )

    private fun getEstimatedSwapAmount(amountData: SendModule.AmountData) = AmountValues(
        "${amountData.primary.getFormatted()} ${Translator.getString(R.string.Swap_AmountEstimated)}",
        amountData.secondary?.getFormatted() ?: "n/a"
    )

    private fun getGuaranteedAmount(amountData: SendModule.AmountData, token: Token) =
        ViewItem.Amount(
            amountData.secondary?.getFormatted(),
            "${amountData.primary.getFormatted()} ${Translator.getString(R.string.Swap_AmountMin)}",
            ValueType.Incoming,
            token
        )

    private fun getMaxAmount(amountData: SendModule.AmountData, token: Token) =
        ViewItem.Amount(
            amountData.secondary?.getFormatted(),
            "${amountData.primary.getFormatted()} ${Translator.getString(R.string.Swap_AmountMax)}",
            ValueType.Outgoing,
            token
        )

    private fun convertError(error: Throwable) =
        when (val convertedError = error.convertedError) {
            is SendEvmTransactionService.TransactionError.InsufficientBalance -> {
                Translator.getString(
                    R.string.EthereumTransaction_Error_InsufficientBalance,
                    coinServiceFactory.baseCoinService.coinValue(convertedError.requiredBalance)
                        .getFormattedFull()
                )
            }
            is EvmError.InsufficientBalanceWithFee,
            is EvmError.ExecutionReverted -> {
                Translator.getString(
                    R.string.EthereumTransaction_Error_InsufficientBalanceForFee,
                    coinServiceFactory.baseCoinService.token.coin.code
                )
            }
            is EvmError.CannotEstimateSwap -> {
                Translator.getString(
                    R.string.EthereumTransaction_Error_CannotEstimate,
                    coinServiceFactory.baseCoinService.token.coin.code
                )
            }
            is EvmError.LowerThanBaseGasLimit -> Translator.getString(R.string.EthereumTransaction_Error_LowerThanBaseGasLimit)
            is EvmError.InsufficientLiquidity -> Translator.getString(R.string.EthereumTransaction_Error_InsufficientLiquidity)
            else -> convertedError.message ?: convertedError.javaClass.simpleName
        }

    fun amountData(value: BigInteger, approximate: Boolean = false): SendModule.AmountData {
        val decimalValue = BigDecimal(value, chainToken.decimals)
        val coinValue = CoinValue(chainToken, decimalValue)

        val primaryAmountInfo = CoinValueInfo(coinValue, approximate)
        val secondaryAmountInfo = rate?.let {
            CurrencyValueInfo(CurrencyValue(it.currency, it.value * decimalValue), approximate)
        }

        return SendModule.AmountData(primaryAmountInfo, secondaryAmountInfo)
    }

}

data class LiquiditySectionViewItem(
    val viewItems: List<ViewItem>
)

sealed class LiquidityViewItem {
    class Subhead(val title: String, val value: String, val iconRes: Int? = null) : LiquidityViewItem()
    class Value(
        val title: String,
        val value: String,
        val type: ValueType,
    ) : LiquidityViewItem()

    class ValueMulti(
        val title: String,
        val primaryValue: String,
        val secondaryValue: String,
        val type: ValueType,
    ) : LiquidityViewItem()

    class AmountMulti(
        val amounts: List<AmountValues>,
        val type: ValueType,
        val token: Token
    ) : LiquidityViewItem()

    class Amount(
        val fiatAmount: String?,
        val coinAmount: String,
        val type: ValueType,
        val token: Token
    ) : LiquidityViewItem()

    class NftAmount(
        val iconUrl: String?,
        val amount: String,
        val type: ValueType,
    ) : LiquidityViewItem()

    class Address(val title: String, val value: String, val showAdd: Boolean, val blockchainType: BlockchainType) : LiquidityViewItem()
    class Input(val value: String) : LiquidityViewItem()
    class TokenItem(val token: Token) : LiquidityViewItem()
    class ContactItem(val contact: Contact) : LiquidityViewItem()
}

data class LiquidityAmountValues(val coinAmount: String, val fiatAmount: String?)

enum class LiquidityValueType {
    Regular, Disabled, Outgoing, Incoming, Warning, Forbidden
}
