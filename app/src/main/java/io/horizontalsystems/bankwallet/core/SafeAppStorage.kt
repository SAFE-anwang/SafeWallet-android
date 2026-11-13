package io.horizontalsystems.bankwallet.core

import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.managers.PassphraseValidator
import io.horizontalsystems.walletkit.core.storage.RedeemStorage
import io.horizontalsystems.walletkit.core.storage.VpnServerStorage

object SafeAppStorage {
    val redeemStorage: RedeemStorage by lazy { RedeemStorage(App.appDatabase) }
    val vpnServerStorage: VpnServerStorage by lazy { VpnServerStorage(App.appDatabase) }
}

val App.Companion.vpnServerStorage: VpnServerStorage
    get() = SafeAppStorage.vpnServerStorage

val App.Companion.redeemStorage: RedeemStorage
    get() = SafeAppStorage.redeemStorage

private val appPassphraseValidator by lazy { PassphraseValidator() }

val App.Companion.passphraseValidator: PassphraseValidator
    get() = appPassphraseValidator
