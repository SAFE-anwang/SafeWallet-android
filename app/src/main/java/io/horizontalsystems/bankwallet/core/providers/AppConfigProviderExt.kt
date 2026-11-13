package io.horizontalsystems.bankwallet.core.providers

import io.horizontalsystems.walletkit.core.providers.IAppConfigProvider

val IAppConfigProvider.maxDecimal: Int
    get() = (this as? AppConfigProvider)?.maxDecimal ?: 8

val IAppConfigProvider.safe4Api: String
    get() = (this as? AppConfigProvider)?.safe4Api ?: ""

val IAppConfigProvider.safeTwitterUser: String
    get() = (this as? AppConfigProvider)?.safeTwitterUser ?: ""
