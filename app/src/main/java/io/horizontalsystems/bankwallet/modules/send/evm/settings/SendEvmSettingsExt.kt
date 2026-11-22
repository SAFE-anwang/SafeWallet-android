package io.horizontalsystems.bankwallet.modules.send.evm.settings

import io.horizontalsystems.walletkit.modules.send.evm.settings.SendEvmSettingsService

val SendEvmSettingsService.nonce: Long?
    get() = state.dataOrNull?.nonce
