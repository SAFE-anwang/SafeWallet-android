package io.horizontalsystems.bankwallet.core.managers

import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.core.managers.EvmBlockchainManager
import io.horizontalsystems.walletkit.core.managers.EvmKitManagerRegistry

fun EvmBlockchainManager.getChain(blockchainType: BlockchainType): Chain =
    EvmKitManagerRegistry.getChain(blockchainType)

fun EvmBlockchainManager.getBaseToken(blockchainType: BlockchainType, @Suppress("UNUSED_PARAMETER") wrappedAddress: String) =
    getBaseToken(blockchainType)
