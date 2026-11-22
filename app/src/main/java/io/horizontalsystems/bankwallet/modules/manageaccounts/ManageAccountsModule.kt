package io.horizontalsystems.bankwallet.modules.manageaccounts

import android.os.Parcelable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.walletkit.core.App
import kotlinx.parcelize.Parcelize

object ManageAccountsModule {
    typealias Mode = io.horizontalsystems.walletkit.modules.manageaccounts.ManageAccountsModule.Mode

    const val popOffOnSuccessKey = "popOffOnSuccess"
    const val popOffInclusiveKey = "popOffInclusive"

    @Parcelize
    data class Input(
        val popOffOnSuccess: Int,
        val popOffInclusive: Boolean,
        val isAnBaoWallet: Boolean = false,
        val isSafe3Wallet: Boolean = false,
    ) : Parcelable

    class Factory(private val mode: Mode) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ManageAccountsViewModel(App.accountManager, mode) as T
        }
    }

    data class AccountViewItem(
        val accountId: String,
        val title: String,
        val subtitle: String,
        val selected: Boolean,
        val backupRequired: Boolean,
        val showAlertIcon: Boolean,
        val isWatchAccount: Boolean,
        val migrationRequired: Boolean,
    )

    data class ActionViewItem(
        @DrawableRes val icon: Int,
        @StringRes val title: Int,
        val callback: () -> Unit
    )

}

typealias ManageAccountsViewModel = io.horizontalsystems.walletkit.modules.manageaccounts.ManageAccountsViewModel