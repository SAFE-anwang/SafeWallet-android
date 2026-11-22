package io.horizontalsystems.bankwallet.modules.balance

import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.modules.balance.BalanceAdapterRepository
import io.horizontalsystems.walletkit.modules.balance.BalanceCache

fun balanceAdapterRepository(): BalanceAdapterRepository =
    BalanceAdapterRepository(
        App.adapterManager,
        BalanceCache(App.appDatabase.enabledWalletsCacheDao()),
        App.torKitManager,
    )
