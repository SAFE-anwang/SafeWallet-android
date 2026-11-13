package io.horizontalsystems.bankwallet.modules.restoreaccount.restoreblockchains

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.stats.StatPage
import io.horizontalsystems.walletkit.entities.AccountType
import io.horizontalsystems.walletkit.modules.enablecoin.blockchaintokens.BlockchainTokensService
import io.horizontalsystems.walletkit.modules.enablecoin.blockchaintokens.BlockchainTokensViewModel
import io.horizontalsystems.walletkit.modules.enablecoin.restoresettings.RestoreSettingsService
import io.horizontalsystems.walletkit.modules.enablecoin.restoresettings.RestoreSettingsViewModel
import io.horizontalsystems.walletkit.modules.restoreaccount.restoreblockchains.RestoreBlockchainsViewModel

object RestoreBlockchainsModule {

    class Factory2(
        private val accountType: AccountType?,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(
                    io.horizontalsystems.bankwallet.modules.restore.restoreotherwallet.privatekey.PrivateKeyImportViewModel::class.java
                )
            ) {
                return io.horizontalsystems.bankwallet.modules.restore.restoreotherwallet.privatekey.PrivateKeyImportViewModel(
                    App.accountFactory,
                ) as T
            }
            throw IllegalArgumentException()
        }
    }

    class Factory(
        private val accountName: String,
        private val accountType: AccountType,
        private val manualBackup: Boolean,
        private val fileBackup: Boolean,
        private val statPage: StatPage,
    ) : ViewModelProvider.Factory {

        private val restoreSettingsService by lazy {
            RestoreSettingsService(App.restoreSettingsManager)
        }
        private val blockchainTokensService by lazy {
            BlockchainTokensService()
        }

        private val isAnBaoWallet =
            (accountType as? AccountType.Mnemonic)?.isAnBaoWallet ?: false
        private val isSafe3Wallet =
            (accountType as? AccountType.Mnemonic)?.isSafe3Wallet ?: false

        private val restoreSelectCoinsService by lazy {
            io.horizontalsystems.walletkit.modules.restoreaccount.restoreblockchains.RestoreBlockchainsService(
                accountName,
                accountType,
                manualBackup,
                fileBackup,
                isAnBaoWallet,
                isSafe3Wallet,
                App.accountFactory,
                App.accountManager,
                App.walletManager,
                App.marketKit,
                App.tokenAutoEnableManager,
                blockchainTokensService,
                restoreSettingsService,
                statPage
            )
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return when (modelClass) {
                RestoreSettingsViewModel::class.java -> {
                    RestoreSettingsViewModel(
                        restoreSettingsService,
                        listOf(restoreSettingsService)
                    ) as T
                }
                RestoreBlockchainsViewModel::class.java -> {
                    RestoreBlockchainsViewModel(
                        restoreSelectCoinsService,
                        listOf(restoreSelectCoinsService)
                    ) as T
                }
                BlockchainTokensViewModel::class.java -> {
                    BlockchainTokensViewModel(blockchainTokensService) as T
                }
                else -> throw IllegalArgumentException()
            }
        }
    }
}