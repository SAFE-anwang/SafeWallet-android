package io.horizontalsystems.walletkit.modules.restoreaccount.restoremnemonic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.managers.PassphraseValidator
import io.horizontalsystems.walletkit.entities.AccountType
import io.horizontalsystems.walletkit.modules.restore.restoremnemonic.RestoreMnemonicService
import io.horizontalsystems.hdwalletkit.Language

object RestoreMnemonicModule {

    class Factory(val isAnBaoWallet: Boolean, val isSafe3Wallet: Boolean) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RestoreMnemonicViewModel(
                App.accountManager,
                App.wordsManager,
                App.thirdKeyboardStorage,
                isAnBaoWallet,
                isSafe3Wallet
            ) as T
        }
    }

    class FactoryHD : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val service = RestoreMnemonicService(App.wordsManager, PassphraseValidator())
            return RestoreHDWalletViewModel(
                App.accountFactory,
                service, listOf(service),
            ) as T
        }
    }

    data class UiState(
        val accountName: String,
        val advancedOptionsEnabled: Boolean,
        val invalidWordRanges: List<IntRange>,
        val error: String?,
        val accountType: AccountType?,
        val wordSuggestions: WordSuggestions?,
        val language: Language,
    )

    data class WordItem(val word: String, val range: IntRange)
    data class State(val allItems: List<WordItem>, val invalidItems: List<WordItem>)
    data class WordSuggestions(val wordItem: WordItem, val options: List<String>)

}
