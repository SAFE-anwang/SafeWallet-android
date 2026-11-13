package io.horizontalsystems.walletkit.core

import io.horizontalsystems.marketkit.models.BlockchainType

val BlockchainType.swappable: Boolean
    get() = this !is BlockchainType.Unsupported