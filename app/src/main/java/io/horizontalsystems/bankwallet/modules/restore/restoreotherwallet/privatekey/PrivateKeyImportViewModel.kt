package io.horizontalsystems.bankwallet.modules.restore.restoreotherwallet.privatekey

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.IAccountFactory
import io.horizontalsystems.walletkit.core.providers.Translator
import io.horizontalsystems.walletkit.entities.AccountType
import io.horizontalsystems.bankwallet.entities.DataState
import io.horizontalsystems.bankwallet.modules.restoreaccount.restoreblockchains.RestoreBlockchainsModule
import io.horizontalsystems.walletkit.modules.restoreaccount.restoreprivatekey.RestorePrivateKeyModule.RestoreError.EmptyText
import io.horizontalsystems.walletkit.modules.restoreaccount.restoreprivatekey.RestorePrivateKeyModule.RestoreError.NoValidKey
import io.horizontalsystems.walletkit.modules.restoreaccount.restoreprivatekey.RestorePrivateKeyModule.RestoreError.NonPrivateKey
import io.horizontalsystems.walletkit.modules.restoreaccount.restoreprivatekey.RestorePrivateKeyModule.RestoreError.NotSupportedDerivedType
import io.horizontalsystems.core.SingleLiveEvent
import io.horizontalsystems.ethereumkit.core.signer.Signer
import io.horizontalsystems.hdwalletkit.HDExtendedKey
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.reactivex.BackpressureStrategy

class PrivateKeyImportViewModel(
    accountFactory: IAccountFactory,
//    private val service: RestorePrivateKeyService
): ViewModel() {

    /*val restoreEnabledLiveData: LiveData<Boolean>
        get() = LiveDataReactiveStreams.fromPublisher(
            service.canRestore.toFlowable(BackpressureStrategy.DROP)
        )*/

    var keyInvalidState = SingleLiveEvent<String?>()

    val successLiveEvent = SingleLiveEvent<Unit>()

    val defaultName = accountFactory.getNextAccountName()

    var accountType: AccountType? = null

    fun resolveAccountType(text: String): AccountType? {
        keyInvalidState.value = null
        return try {
            accountType(text)
            return accountType
        } catch (e: Throwable) {
            keyInvalidState.value = Translator.getString(R.string.Restore_PrivateKey_InvalidKey)
            null
        }
    }

    private fun accountType(text: String) {
        val textCleaned = text.trim()

        if (textCleaned.isEmpty()) {
            throw EmptyText
        }

        try {
            val extendedKey = HDExtendedKey(textCleaned)
            if (!extendedKey.isPublic) {
                when (extendedKey.derivedType) {
                    HDExtendedKey.DerivedType.Master,
                    HDExtendedKey.DerivedType.Account -> {
                        accountType = AccountType.HdExtendedKey(extendedKey.serializePrivate())
                    }
                    else -> throw NotSupportedDerivedType
                }
            } else {
                throw NonPrivateKey
            }
        } catch (e: Throwable) {
            //do nothing
        }

        try {
            val privateKey = Signer.privateKey(text)
            accountType = AccountType.EvmPrivateKey(privateKey)
            return
        } catch (e: Throwable) {
            //do nothing
        }

        throw NoValidKey
    }

    fun onRestore(accountType: AccountType) {
//        service.restore(accountType)
        successLiveEvent.call()
    }

    fun enable(type: String) {
        val blockchain = when(type) {
            "ETH" -> Blockchain(BlockchainType.Ethereum, "Ethereum", null)
            "BTC" -> Blockchain(BlockchainType.Bitcoin, "bitcoin", null)
            else -> {
                Blockchain(BlockchainType.Ethereum, "Ethereum", null)
            }
        }
//        service.enable(blockchain)
    }

    fun disable(type: String) {
        val blockchain = when(type) {
            "ETH" -> Blockchain(BlockchainType.Ethereum, "Ethereum", null)
            "BTC" -> Blockchain(BlockchainType.Bitcoin, "bitcoin", null)
            else -> {
                Blockchain(BlockchainType.Ethereum, "Ethereum", null)
            }
        }
//        service.disable(blockchain)
    }

}
