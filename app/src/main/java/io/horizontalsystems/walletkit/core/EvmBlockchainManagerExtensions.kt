package io.horizontalsystems.walletkit.core
import io.horizontalsystems.walletkit.core.getEvmKitManager

import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.core.managers.EvmBlockchainManager
import io.horizontalsystems.walletkit.core.managers.EvmKitManager
import io.horizontalsystems.walletkit.core.managers.EvmKitManagerRegistry

fun EvmBlockchainManager.getEvmKitManager(blockchainType: BlockchainType): EvmKitManager =
    EvmKitManagerRegistry.getEvmKitManager(blockchainType)