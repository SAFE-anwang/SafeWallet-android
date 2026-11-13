package io.horizontalsystems.walletkit.core.managers

import io.horizontalsystems.marketkit.models.BlockchainType

fun EvmBlockchainManager.getEvmKitManager(blockchainType: BlockchainType): EvmKitManager =
    EvmKitManagerRegistry.getEvmKitManager(blockchainType)