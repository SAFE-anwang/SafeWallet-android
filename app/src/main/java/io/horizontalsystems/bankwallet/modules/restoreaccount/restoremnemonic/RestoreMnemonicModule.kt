package io.horizontalsystems.bankwallet.modules.restoreaccount.restoremnemonic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.bankwallet.modules.restore.restoremnemonic.RestoreMnemonicService
import io.horizontalsystems.bankwallet.core.passphraseValidator
import io.horizontalsystems.walletkit.core.App

object RestoreMnemonicModule {

    class FactoryHD : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val service = RestoreMnemonicService(App.wordsManager, App.passphraseValidator)
            return RestoreHDWalletViewModel(App.accountFactory, service, listOf(service)) as T
        }
    }
}
