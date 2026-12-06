package io.horizontalsystems.walletkit.chain.evm

import androidx.compose.runtime.Composable
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.EvmKitAccess
import io.horizontalsystems.walletkit.core.chain.SendChainSettings
import io.horizontalsystems.walletkit.core.IAdapter
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.ITransactionsAdapter
import io.horizontalsystems.walletkit.core.EvmError
import io.horizontalsystems.walletkit.core.adapters.Eip20Adapter
import io.horizontalsystems.walletkit.core.adapters.EvmAdapter
import io.horizontalsystems.walletkit.core.adapters.EvmTransactionsAdapter
import io.horizontalsystems.walletkit.core.address.AddressChecker
import io.horizontalsystems.walletkit.core.address.Eip20AddressValidator
import io.horizontalsystems.walletkit.core.chain.ChainKeyRow
import io.horizontalsystems.walletkit.core.chain.ChainPlugin
import io.horizontalsystems.walletkit.core.managers.EvmKitManagerRegistry
import io.horizontalsystems.walletkit.core.managers.resolveEvmTransactionSource
import io.horizontalsystems.walletkit.core.managers.RestoreSettings
import io.horizontalsystems.walletkit.core.stats.StatPage
import io.horizontalsystems.walletkit.core.toPrivateKeyBytes
import io.horizontalsystems.walletkit.core.toRawHexString
import io.horizontalsystems.walletkit.entities.Account
import io.horizontalsystems.walletkit.entities.AccountType
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.entities.evmAddress
import io.horizontalsystems.walletkit.modules.addtoken.AddEvmTokenBlockchainService
import io.horizontalsystems.walletkit.modules.addtoken.AddTokenModule
import io.horizontalsystems.walletkit.modules.address.AddressHandlerEvm
import io.horizontalsystems.walletkit.modules.address.IAddressHandler
import io.horizontalsystems.walletkit.modules.manageaccount.evmaddress.AddressPage
import io.horizontalsystems.walletkit.modules.manageaccount.evmprivatekey.PrivateKeyPage
import io.horizontalsystems.walletkit.modules.multiswap.action.ISwapProviderAction
import io.horizontalsystems.walletkit.modules.multiswap.providers.EvmSwapHelper
import io.horizontalsystems.walletkit.modules.multiswap.sendtransaction.AbstractSendTransactionService
import io.horizontalsystems.walletkit.modules.multiswap.sendtransaction.SendTransactionData
import io.horizontalsystems.walletkit.modules.multiswap.sendtransaction.SendTransactionServiceEvm
import io.horizontalsystems.walletkit.modules.multiswap.sendtransaction.toEvmTransactionData
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.modules.nav3.HSPage
import io.horizontalsystems.walletkit.modules.opencryptopay.OcpConfirmData
import io.horizontalsystems.walletkit.modules.opencryptopay.OpenCryptoPayEvmConfirmationPage
import io.horizontalsystems.walletkit.modules.send.address.EnterAddressValidator
import io.horizontalsystems.walletkit.modules.send.address.EvmAddressValidator
import io.horizontalsystems.walletkit.modules.send.evm.v2.EvmSendSettings
import io.horizontalsystems.walletkit.modules.send.evm.v2.Safe4SendFormTimeLock
import io.horizontalsystems.walletkit.modules.send.evm.v2.SendEvmSettingsPage
import io.horizontalsystems.walletkit.modules.transactionInfo.options.SpeedUpCancelType
import io.horizontalsystems.walletkit.modules.transactionInfo.options.TransactionSpeedUpCancelPage
import io.horizontalsystems.walletkit.modules.transactions.TransactionSource
import io.horizontalsystems.walletkit.modules.walletconnect.IWCWalletRequestHandler
import io.horizontalsystems.walletkit.modules.walletconnect.WCWalletRequestHandler
import io.horizontalsystems.walletkit.modules.walletconnect.handler.IWCHandler
import io.horizontalsystems.walletkit.modules.walletconnect.handler.WCHandlerEvm
import io.horizontalsystems.walletkit.modules.walletconnect.request.WcRequestEvm
import io.horizontalsystems.ethereumkit.api.jsonrpc.JsonRpc
import io.horizontalsystems.ethereumkit.core.EthereumKit
import io.horizontalsystems.ethereumkit.models.Address as EvmAddress
import io.horizontalsystems.ethereumkit.core.signer.Signer
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.marketkit.models.TokenType
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.reflect.KClass

/**
 * Plugin for one EVM blockchain. Registered once per chain in
 * [io.horizontalsystems.walletkit.core.managers.EvmBlockchainManager.blockchainTypes];
 * hooks that exist once for the whole EVM family (WalletConnect handlers, DEX swap
 * providers, key rows, error conversion) are contributed by the Ethereum instance only.
 */
class EvmChainPlugin(override val blockchainType: BlockchainType) : ChainPlugin {

    init {
        installEvmKitAccess()
    }

    // EVM transfers carry no memo; the calldata comes from the kit via depositTransferData.
    // Safe4 TimeLock (settings) is applied onto the kit TransactionData before projection.
    override fun sendTransactionData(
        token: Token,
        amount: BigDecimal,
        address: String,
        memo: String?,
        extraInput: String?,
        settings: SendChainSettings?,
    ): SendTransactionData? {
        val adapter = App.adapterManager.getAdapterForToken<ISendEthereumAdapter>(token) ?: return null
        val transactionData = adapter.getTransactionData(amount, EvmAddress(address))
        val evmSettings = settings as? EvmSendSettings
        // Native SAFE only — SRC20 tokens do not support TimeLock.
        if (EvmSendSettings.timeLockSupported(token)) {
            evmSettings?.lockTimeDays()?.let { days ->
                transactionData.lockTime = days
            }
        }
        return SendTransactionData.Evm(transactionData.toEvmTransactionData(), gasLimit = null)
    }

    override fun sendSettingsPage(wallet: Wallet, address: String?): HSPage? =
        if (EvmSendSettings.timeLockSupported(wallet.token)) {
            SendEvmSettingsPage(wallet)
        } else {
            null
        }

    @Composable
    override fun SendFormExtraContent(
        wallet: Wallet,
        settings: SendChainSettings?,
        amount: BigDecimal?,
        isPrivateSend: Boolean,
        onChangeSettings: (SendChainSettings?) -> Unit,
    ) {
        Safe4SendFormTimeLock(
            wallet = wallet,
            settings = settings as? EvmSendSettings,
            amount = amount,
            isPrivateSend = isPrivateSend,
            onChangeSettings = onChangeSettings,
        )
    }

    override fun sendFormExtraError(
        wallet: Wallet,
        amount: BigDecimal?,
        settings: SendChainSettings?,
    ): String? {
        if (!EvmSendSettings.timeLockSupported(wallet.token)) return null
        val evmSettings = settings as? EvmSendSettings ?: return null
        return if (EvmSendSettings.lockAmountTooSmall(amount, evmSettings)) {
            io.horizontalsystems.walletkit.core.providers.Translator.getString(R.string.Safe_Four_Vote_Amount_Error)
        } else {
            null
        }
    }

    // SRC20 tokens do not support TimeLock; no pre-send approve action.
    override suspend fun sendFormExtraAction(
        wallet: Wallet,
        amount: BigDecimal?,
        settings: SendChainSettings?,
    ): ISwapProviderAction? = null

    private val isFamilyAnchor get() = blockchainType == BlockchainType.Ethereum

    private val evmKitManager get() = EvmKitManagerRegistry.getEvmKitManager(blockchainType)

    override fun createAdapter(wallet: Wallet, restoreSettings: RestoreSettings): IAdapter? =
        when (val tokenType = wallet.token.type) {
            TokenType.Native -> {
                val evmKitWrapper = evmKitManager.getEvmKitWrapper(wallet.account, blockchainType)
                EvmAdapter(evmKitWrapper, App.coinManager)
            }

            is TokenType.Eip20 -> {
                val evmKitWrapper = evmKitManager.getEvmKitWrapper(wallet.account, blockchainType)
                App.evmBlockchainManager.getBaseToken(blockchainType)?.let { baseToken ->
                    Eip20Adapter(
                        App.instance,
                        evmKitWrapper,
                        tokenType.address,
                        baseToken,
                        App.coinManager,
                        wallet,
                        App.evmLabelManager,
                    )
                }
            }

            else -> null
        }

    override fun createTransactionsAdapter(source: TransactionSource): ITransactionsAdapter? {
        val evmKitWrapper = evmKitManager.getEvmKitWrapper(source.account, blockchainType)
        // Fall back to an enabled native wallet token when MarketKit lost the catalog row
        // (common for SafeFour after HS dumps) — otherwise tx history stays empty forever.
        val baseCoin = App.evmBlockchainManager.getBaseToken(blockchainType)
            ?: App.walletManager.activeWallets.firstOrNull {
                it.token.blockchainType == blockchainType && it.token.type == TokenType.Native
            }?.token
            ?: return null

        return EvmTransactionsAdapter(
            evmKitWrapper,
            baseCoin,
            App.coinManager,
            source,
            resolveEvmTransactionSource(blockchainType, App.appConfigProvider),
            App.evmLabelManager,
        )
    }

    override fun unlink(account: Account) {
        evmKitManager.unlink(account)
    }

    override val walletReloadTrigger: Flow<*>
        get() = evmKitManager.evmKitUpdatedFlow

    override suspend fun refreshKit() {
        evmKitManager.evmKitWrapper?.evmKit?.refresh()
    }

    override fun statusInfo(): Map<String, Any>? = evmKitManager.statusInfo

    override suspend fun onAppStart() {
        if (isFamilyAnchor) {
            EthereumKit.init()
        }
    }

    override suspend fun swapDestinationAddress(account: Account): String? =
        account.type.evmAddress(EvmKitManagerRegistry.getChain(blockchainType))?.eip55

    override fun analyticsAddress(accountType: AccountType): String? =
        if (isFamilyAnchor) {
            accountType.evmAddress(EvmKitManagerRegistry.getChain(blockchainType))?.hex
        } else {
            null
        }

    override suspend fun eip20Allowance(token: Token, spenderAddress: String): BigDecimal? =
        EvmSwapHelper.getAllowance(token, spenderAddress)

    override suspend fun eip20ApproveAction(
        allowance: BigDecimal?,
        amountIn: BigDecimal,
        spenderAddress: String,
        token: Token,
    ): ISwapProviderAction? = EvmSwapHelper.actionApprove(allowance, amountIn, spenderAddress, token)

    override fun sendTransactionService(token: Token): AbstractSendTransactionService =
        SendTransactionServiceEvm(blockchainType)

    override fun depositTransferData(
        token: Token,
        amount: BigDecimal,
        address: String,
    ): SendTransactionData? {
        val adapter = App.adapterManager.getAdapterForToken<ISendEthereumAdapter>(token) ?: return null
        val transactionData = adapter.getTransactionData(amount, EvmAddress(address))

        return SendTransactionData.Evm(transactionData.toEvmTransactionData(), gasLimit = null)
    }

    override fun wcHandlers(): List<IWCHandler> =
        if (isFamilyAnchor) listOf(WCHandlerEvm()) else emptyList()

    override fun wcWalletRequestHandler(): IWCWalletRequestHandler? =
        if (isFamilyAnchor) WCWalletRequestHandler(App.evmBlockchainManager) else null

    @Composable
    override fun WcRequestSheetScreen(navigation: HSNavigation): Boolean {
        WcRequestEvm(navigation)
        return true
    }

    override fun addressHandlers(): List<IAddressHandler> = listOf(AddressHandlerEvm(blockchainType))

    override fun addressValidator(token: Token): EnterAddressValidator = EvmAddressValidator()

    override fun blacklistAddressChecker(): AddressChecker? =
        if (isFamilyAnchor) Eip20BlacklistAddressChecker(Eip20AddressValidator(App.evmSyncSourceManager)) else null

    override val supportsCustomTokens: Boolean get() = true

    override fun addTokenBlockchainService(blockchain: Blockchain): AddTokenModule.IAddTokenBlockchainService =
        AddEvmTokenBlockchainService.getInstance(blockchain)

    override fun openCryptoPayConfirmationPage(
        data: OcpConfirmData,
        sendEntryPointDestId: KClass<out HSPage>,
    ): HSPage = OpenCryptoPayEvmConfirmationPage(
        OpenCryptoPayEvmConfirmationPage.Input(
            wallet = data.wallet,
            callbackUrl = data.callbackUrl,
            quoteId = data.quoteId,
            paymentId = data.paymentId,
            method = data.method,
            asset = data.asset,
            assetAmount = data.assetAmount,
            blockchainType = data.blockchainType,
            merchant = data.merchant,
            expirationIso = data.expirationIso,
            minFee = data.minFee,
            sendEntryPointDestId = sendEntryPointDestId,
        )
    )

    override fun resendTransactionPage(type: SpeedUpCancelType, transactionHash: String): HSPage =
        TransactionSpeedUpCancelPage(
            TransactionSpeedUpCancelPage.Input(blockchainType, type, transactionHash)
        )

    override fun convertError(throwable: Throwable): Throwable? {
        if (!isFamilyAnchor) return null
        if (throwable !is JsonRpc.ResponseError.RpcError) return null

        val message = throwable.error.message
        return if (message.contains("insufficient funds for transfer") ||
            message.contains("gas required exceeds allowance")
        ) {
            EvmError.InsufficientBalanceWithFee
        } else if (message.contains("max fee per gas less than block base fee") ||
            message.contains("fee cap less than block base fee")
        ) {
            EvmError.LowerThanBaseGasLimit
        } else if (message.contains("execution reverted")) {
            EvmError.ExecutionReverted(message)
        } else {
            EvmError.RpcError(message)
        }
    }

    override fun privateKeyRows(account: Account): List<ChainKeyRow> {
        if (!isFamilyAnchor) return emptyList()

        val privateKey = when (val accountType = account.type) {
            is AccountType.Mnemonic -> {
                val chain = EvmKitManagerRegistry.getChain(BlockchainType.Ethereum)
                toHexString(
                    Signer.privateKey(
                        accountType.words,
                        accountType.passphrase,
                        chain,
                        account.isAnBaoWallet,
                        account.isSafe3Wallet,
                    )
                )
            }

            is AccountType.EvmPrivateKey -> toHexString(accountType.key)
            else -> null
        } ?: return emptyList()

        return listOf(
            ChainKeyRow(
                titleRes = R.string.PrivateKeys_EvmPrivateKey,
                descriptionRes = R.string.PrivateKeys_EvmPrivateKeyDescription,
                page = PrivateKeyPage(PrivateKeyPage.Input(privateKey, PrivateKeyPage.Type.Evm)),
                statPage = StatPage.EvmPrivateKey,
            )
        )
    }

    override fun publicKeyRows(account: Account): List<ChainKeyRow> {
        if (!isFamilyAnchor) return emptyList()

        val evmAddress = when (val accountType = account.type) {
            is AccountType.Mnemonic -> {
                val chain = EvmKitManagerRegistry.getChain(BlockchainType.Ethereum)
                Signer.address(
                    accountType.words,
                    accountType.passphrase,
                    chain,
                    account.isAnBaoWallet,
                    account.isSafe3Wallet,
                ).eip55
            }

            is AccountType.EvmPrivateKey -> Signer.address(accountType.key).eip55
            else -> null
        } ?: return emptyList()

        return listOf(
            ChainKeyRow(
                titleRes = R.string.PublicKeys_EvmAddress,
                descriptionRes = R.string.PublicKeys_EvmAddress_Description,
                page = AddressPage(AddressPage.Input(evmAddress, AddressPage.Type.Evm)),
                statPage = StatPage.EvmAddress,
            )
        )
    }


    override fun clearAccountData(accountId: String) {
        if (isFamilyAnchor) {
            EvmAdapter.clear(accountId)
            Eip20Adapter.clear(accountId)
        }
    }

    private fun toHexString(key: BigInteger): String = key.toPrivateKeyBytes().toRawHexString()

    companion object {
        @Volatile
        private var accessInstalled = false

        private fun installEvmKitAccess() {
            if (accessInstalled) return
            synchronized(this) {
                if (accessInstalled) return
                EvmKitAccess.provider = object : EvmKitAccess.Provider {
                    override fun getReceiveAddressHex(
                        account: Account,
                        blockchainType: BlockchainType,
                    ): String? = try {
                        EvmKitManagerRegistry
                            .getEvmKitManager(blockchainType)
                            .getEvmKitWrapper(account, blockchainType)
                            .evmKit.receiveAddress.hex
                    } catch (_: Exception) {
                        null
                    }

                    override fun getPrivateKeyHex(blockchainType: BlockchainType): String? {
                        val account = App.accountManager.activeAccount ?: return null
                        return try {
                            EvmKitManagerRegistry
                                .getEvmKitManager(blockchainType)
                                .getEvmKitWrapper(account, blockchainType)
                                .signer?.privateKey?.toString(16)
                        } catch (_: Exception) {
                            null
                        }
                    }

                    override fun resyncSafeFour() {
                        EvmKitManagerRegistry.resyncSafeFour()
                    }
                }
                accessInstalled = true
            }
        }
    }
}

/** Consults the USDT/USDC/PYUSD blacklist and freeze contract methods for EVM tokens. */
private class Eip20BlacklistAddressChecker(
    private val eip20AddressValidator: Eip20AddressValidator,
) : AddressChecker {

    override suspend fun isClear(
        address: io.horizontalsystems.walletkit.entities.Address,
        token: Token,
    ): Boolean = eip20AddressValidator.isClear(address, token)

    override fun supports(token: Token): Boolean = eip20AddressValidator.supports(token)
}
